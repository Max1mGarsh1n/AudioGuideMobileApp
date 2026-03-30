package ru.com.audioguidemobileappbackend.audio.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.com.audioguidemobileappbackend.audio.SupportedLanguages;
import ru.com.audioguidemobileappbackend.audio.dto.AudioStatusDto;
import ru.com.audioguidemobileappbackend.audio.dto.AudioTaskMessage;
import ru.com.audioguidemobileappbackend.audio.entity.AudioFile;
import ru.com.audioguidemobileappbackend.audio.repository.AudioFileRepository;
import ru.com.audioguidemobileappbackend.config.RabbitMQConfig;
import ru.com.audioguidemobileappbackend.tour.entity.TourPoint;
import ru.com.audioguidemobileappbackend.tour.entity.TourPointTranslation;
import ru.com.audioguidemobileappbackend.tour.repository.TourPointRepository;
import ru.com.audioguidemobileappbackend.translation.dto.TranslationTaskMessage;
import ru.com.audioguidemobileappbackend.translation.repository.TourPointTranslationRepository;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AudioService {

    private final AudioFileRepository audioFileRepository;
    private final TourPointRepository tourPointRepository;
    private final TourPointTranslationRepository translationRepository;
    private final RabbitTemplate rabbitTemplate;

    private static final int MAX_ATTEMPTS = 3;

    /**
     * Клиент вызывает при приближении к точке.
     *
     * Флоу:
     * 1. Аудио готово → вернуть url
     * 2. Аудио в процессе → вернуть статус
     * 3. Аудио нет:
     *    - ru: сразу → audio.queue
     *    - другой язык: перевод есть → audio.queue, нет → translation.queue
     */
    @Transactional
    public AudioStatusDto getOrRequestAudio(Long tourPointId, String language) {

        if (!SupportedLanguages.isSupported(language)) {
            return AudioStatusDto.failed("Language not supported: " + language);
        }

        // Смотрим на существующую запись аудио
        Optional<AudioFile> existingAudio = audioFileRepository
                .findByTourPointIdAndLanguage(tourPointId, language);

        if (existingAudio.isPresent()) {
            AudioFile af = existingAudio.get();
            return switch (af.getStatus()) {
                case "completed"  -> AudioStatusDto.ready(af.getFileUrl(), af.getDurationSeconds());
                case "processing" -> AudioStatusDto.processing();
                case "failed"     -> handleFailedAudio(af, tourPointId, language);
                default           -> AudioStatusDto.pending();
            };
        }

        // Нет записи — стартуем пайплайн
        return startAudioPipeline(tourPointId, language);
    }

    // ---- Вспомогательные методы ----

    private AudioStatusDto startAudioPipeline(Long tourPointId, String language) {
        // Сначала создаём pending запись — это защита от дублирования задач
        AudioFile pendingRecord = createPendingAudioRecord(tourPointId, language);
        if (pendingRecord == null) {
            // Уже создано другим потоком, просто ждём
            return AudioStatusDto.pending();
        }

        if (SupportedLanguages.RUSSIAN.equals(language)) {
            TourPoint point = getPoint(tourPointId);
            String text = point.getDescriptionRu();

            // Фоллбэк на заголовок если нет описания
            if (text == null || text.isBlank()) {
                text = point.getTitleRu();
            }

            if (text == null || text.isBlank()) {
                log.warn("TourPoint {} has no text at all, skipping audio", tourPointId);
                pendingRecord.setStatus("failed");
                pendingRecord.setErrorMessage("No text to synthesize");
                audioFileRepository.save(pendingRecord);
                return AudioStatusDto.failed("Point has no text");
            }

            sendToAudioQueue(tourPointId, language, text);
            log.info("Queued RU audio for point {}", tourPointId);

        } else {
            Optional<TourPointTranslation> translation = translationRepository
                    .findByTourPointIdAndLanguage(tourPointId, language);

            if (translation.isPresent() && "completed".equals(translation.get().getTranslationStatus())) {
                // Перевод готов — сразу TTS
                String text = resolveTextForTts(translation.get());
                sendToAudioQueue(tourPointId, language, text);
                log.info("Queued audio for point {} in {} (translation ready)", tourPointId, language);
            } else if (translation.isEmpty()) {
                // Нет перевода — сначала перевод, TranslationWorker сам запустит TTS
                requestTranslation(tourPointId, language);
                log.info("Queued translation for point {} → {}", tourPointId, language);
            }
            // Если перевод pending/processing — просто ждём, pending audio запись уже есть
        }

        return AudioStatusDto.pending();
    }

    /** Для языков без TTS — убеждаемся что перевод запрошен */
    private AudioStatusDto ensureTranslationExists(Long tourPointId, String language) {
        Optional<TourPointTranslation> translation = translationRepository
                .findByTourPointIdAndLanguage(tourPointId, language);

        if (translation.isEmpty()) {
            requestTranslation(tourPointId, language);
            return AudioStatusDto.pending();
        }

        return switch (translation.get().getTranslationStatus()) {
            case "completed" -> AudioStatusDto.translationOnly(
                    translation.get().getTitle(),
                    translation.get().getDescription()
            );
            case "failed"    -> AudioStatusDto.failed("Translation failed");
            default          -> AudioStatusDto.pending();
        };
    }

    /** Ретрай для failed аудио */
    private AudioStatusDto handleFailedAudio(AudioFile audioFile, Long tourPointId, String language) {
        if (audioFile.getAttempts() >= MAX_ATTEMPTS) {
            return AudioStatusDto.failed("Failed after " + MAX_ATTEMPTS + " attempts");
        }

        log.info("Retrying audio pointId={}, lang={}, attempt {}/{}",
                tourPointId, language, audioFile.getAttempts() + 1, MAX_ATTEMPTS);

        if (SupportedLanguages.RUSSIAN.equals(language)) {
            TourPoint point = getPoint(tourPointId);
            sendToAudioQueue(tourPointId, language, point.getDescriptionRu());
        } else {
            translationRepository.findByTourPointIdAndLanguage(tourPointId, language)
                    .filter(t -> "completed".equals(t.getTranslationStatus()))
                    .ifPresent(t -> sendToAudioQueue(tourPointId, language, resolveTextForTts(t)));
        }

        audioFile.setStatus("pending");
        audioFileRepository.save(audioFile);
        return AudioStatusDto.pending();
    }

    /**
     * Создаёт pending запись. Возвращает null если запись уже существует.
     */
    private AudioFile createPendingAudioRecord(Long tourPointId, String language) {
        try {
            TourPoint point = getPoint(tourPointId);
            return audioFileRepository.save(
                    AudioFile.builder()
                            .tourPoint(point)
                            .language(language)
                            .status("pending")
                            .attempts(0)
                            .build()
            );
        } catch (DataIntegrityViolationException e) {
            log.debug("Audio record already exists for pointId={}, lang={}", tourPointId, language);
            return null;
        }
    }

    /** Текст для синтеза — описание, если пустое — заголовок */
    private String resolveTextForTts(TourPointTranslation translation) {
        if (translation.getDescription() != null && !translation.getDescription().isBlank()) {
            return translation.getDescription();
        }
        return translation.getTitle();
    }

    private TourPoint getPoint(Long tourPointId) {
        return tourPointRepository.findById(tourPointId)
                .orElseThrow(() -> new RuntimeException("TourPoint not found: " + tourPointId));
    }

    private void sendToAudioQueue(Long tourPointId, String language, String text) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXCHANGE,
                RabbitMQConfig.AUDIO_ROUTING_KEY,
                AudioTaskMessage.builder()
                        .tourPointId(tourPointId)
                        .language(language)
                        .textToSynthesize(text)
                        .build()
        );
    }

    private void requestTranslation(Long tourPointId, String language) {
        TourPoint point = getPoint(tourPointId);
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXCHANGE,
                RabbitMQConfig.TRANSLATION_ROUTING_KEY,
                TranslationTaskMessage.builder()
                        .tourPointId(tourPointId)
                        .targetLanguage(language)
                        .titleRu(point.getTitleRu())
                        .descriptionRu(point.getDescriptionRu())
                        .build()
        );
    }
}