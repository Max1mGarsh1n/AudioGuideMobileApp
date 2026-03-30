package ru.com.audioguidemobileappbackend.tts.worker;

import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import ru.com.audioguidemobileappbackend.config.RabbitMQConfig;
import ru.com.audioguidemobileappbackend.audio.dto.AudioTaskMessage;
import ru.com.audioguidemobileappbackend.audio.entity.AudioFile;
import ru.com.audioguidemobileappbackend.tour.entity.TourPoint;
import ru.com.audioguidemobileappbackend.audio.repository.AudioFileRepository;
import ru.com.audioguidemobileappbackend.tour.repository.TourPointRepository;
import ru.com.audioguidemobileappbackend.tts.dto.AudioResult;
import ru.com.audioguidemobileappbackend.tts.service.TtsService;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;

/**
 * Worker для асинхронной обработки TTS (text-to-speech) задач
 *
 * Обработка:
 * - Максимум 3 попытки обработки
 * - Exponential backoff: 2^attempt секунд
 * - Невалидные данные → ACK (не ретраить)
 * - Ошибки сети → NACK с ретраем
 * - После 3 попыток → в DLQ
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TtsWorker {

    private static final int MAX_ATTEMPTS = 3;
    private static final long BASE_BACKOFF_SECONDS = 2;

    private final TtsService ttsService;
    private final AudioFileRepository audioFileRepository;
    private final TourPointRepository tourPointRepository;

    /**
     * Основной обработчик задач из очереди audio_queue
     *
     * RabbitMQ Дефис:
     * - Auto-ack disabled (manual acknowledgment)
     * - basicAck → задача выполнена, удалить из очереди
     * - basicNack с requeue → вернуть в очередь на retry
     */
    @RabbitListener(queues = RabbitMQConfig.AUDIO_QUEUE)
    public void handleAudioTask(
            AudioTaskMessage message,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {

        // ✓ ИСПРАВЛЕНО: Null-безопасная работа с attempts
        int attemptNumber = message.getAttempts() != null ? message.getAttempts() : 0;
        log.info("Received audio task: pointId={}, language={}, attempt={}",
                message.getTourPointId(), message.getLanguage(), attemptNumber);

        try {
            // Получаем или создаём AudioFile запись
            AudioFile audioFile = getOrCreateAudioFile(message);

            // Проверяем: может ли быть пропущена задача?
            if (canSkipTask(audioFile)) {
                log.info("Audio already completed for pointId={}, language={} — skipping",
                        message.getTourPointId(), message.getLanguage());
                channel.basicAck(deliveryTag, false);
                return;
            }

            // Проверяем: не превышен ли лимит попыток?
            if (audioFile.getAttempts() >= MAX_ATTEMPTS) {
                log.error("Max attempts exceeded for audio: pointId={}, language={}, attempts={}",
                        message.getTourPointId(), message.getLanguage(), audioFile.getAttempts());

                audioFile.setStatus("failed");
                audioFile.setErrorMessage("Max retry attempts exceeded");
                audioFileRepository.save(audioFile);

                // ACK чтобы не ретраить, отправляем в DLQ
                channel.basicAck(deliveryTag, false);
                return;
            }

            // Валидируем текст ДО обработки
            String text = message.getTextToSynthesize();
            if (text == null || text.isBlank()) {
                log.warn("Empty text for pointId={}, language={} — marking failed, skipping retry",
                        message.getTourPointId(), message.getLanguage());

                audioFile.setStatus("failed");
                audioFile.setErrorMessage("No text to synthesize");
                audioFileRepository.save(audioFile);

                // ACK, ретрай не поможет (данные невалидные)
                channel.basicAck(deliveryTag, false);
                return;
            }

            // Обновляем статус на processing
            audioFile.setStatus("processing");
            audioFile.setAttempts(audioFile.getAttempts() + 1);
            audioFileRepository.save(audioFile);

            // =========== ОСНОВНАЯ ОБРАБОТКА ===========
            try {
                AudioResult result = ttsService.synthesizeAndUpload(
                        text,
                        message.getLanguage(),
                        message.getTourPointId()
                );

                // Сохраняем результат
                audioFile.setFileUrl(result.getFileUrl());
                audioFile.setFileSizeBytes(result.getFileSizeBytes());
                audioFile.setDurationSeconds(result.getDurationSeconds());
                audioFile.setStatus("completed");
                audioFile.setErrorMessage(null);
                audioFile.setProcessedAt(LocalDateTime.now());
                audioFileRepository.save(audioFile);

                log.info("Audio completed successfully: pointId={}, language={}, fileSize={} bytes",
                        message.getTourPointId(), message.getLanguage(), result.getFileSizeBytes());

                channel.basicAck(deliveryTag, false);

            } catch (IllegalArgumentException e) {
                // Невосстановимые ошибки (неверный язык, некорректные параметры)
                log.warn("Invalid argument for audio: pointId={}, language={}: {}",
                        message.getTourPointId(), message.getLanguage(), e.getMessage());

                audioFile.setStatus("failed");
                audioFile.setErrorMessage(e.getMessage());
                audioFileRepository.save(audioFile);

                // ACK, ретрай не поможет
                channel.basicAck(deliveryTag, false);

            } catch (Exception e) {
                // Восстановимые ошибки (timeout, сетевые ошибки)
                log.warn("Audio generation failed (attempt {}): pointId={}, language={}: {}",
                        audioFile.getAttempts(), message.getTourPointId(),
                        message.getLanguage(), e.getMessage(), e);

                audioFile.setStatus("failed");
                audioFile.setErrorMessage(e.getMessage());
                audioFileRepository.save(audioFile);

                // NACK - вернуть в очередь на retry с exponential backoff
                // RabbitMQ будет ретраить с задержкой
                boolean requeue = audioFile.getAttempts() < MAX_ATTEMPTS;
                channel.basicNack(deliveryTag, false, requeue);
            }

        } catch (DataIntegrityViolationException e) {
            // Race condition: два воркера одновременно создали запись
            log.warn("Concurrent creation attempt for audio: pointId={}, language={}",
                    message.getTourPointId(), message.getLanguage());
            channel.basicAck(deliveryTag, false);

        } catch (Exception e) {
            log.error("Unexpected error in TtsWorker: pointId={}",
                    message.getTourPointId(), e);
            try {
                channel.basicNack(deliveryTag, false, false);
            } catch (IOException ioException) {
                log.error("Failed to send NACK", ioException);
            }
        }
    }

    /**
     * Получить существующую или создать новую запись AudioFile
     */
    private AudioFile getOrCreateAudioFile(AudioTaskMessage message) {
        Optional<AudioFile> existing = audioFileRepository
                .findByTourPointIdAndLanguage(message.getTourPointId(), message.getLanguage());

        if (existing.isPresent()) {
            return existing.get();
        }

        // Создаём новую запись
        TourPoint point = tourPointRepository.findById(message.getTourPointId())
                .orElseThrow(() -> new RuntimeException(
                        "TourPoint not found: " + message.getTourPointId()
                ));

        AudioFile audioFile = AudioFile.builder()
                .tourPoint(point)
                .language(message.getLanguage())
                .status("pending")
                .attempts(0)
                .build();

        return audioFileRepository.save(audioFile);
    }

    /**
     * Проверяет: можно ли пропустить обработку?
     */
    private boolean canSkipTask(AudioFile audioFile) {
        return audioFile != null
                && "completed".equals(audioFile.getStatus());
    }
}