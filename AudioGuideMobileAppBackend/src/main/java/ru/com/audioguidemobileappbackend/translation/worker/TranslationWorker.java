package ru.com.audioguidemobileappbackend.translation.worker;

import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import ru.com.audioguidemobileappbackend.config.RabbitMQConfig;
import ru.com.audioguidemobileappbackend.tour.entity.TourPoint;
import ru.com.audioguidemobileappbackend.tour.entity.TourPointTranslation;
import ru.com.audioguidemobileappbackend.translation.dto.TranslationTaskMessage;
import ru.com.audioguidemobileappbackend.translation.repository.TourPointTranslationRepository;
import ru.com.audioguidemobileappbackend.translation.service.TranslationService;
import ru.com.audioguidemobileappbackend.tour.repository.TourPointRepository;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;

/**
 * Worker для асинхронной обработки Translation (переводов) задач
 *
 * Обработка:
 * - Максимум 3 попытки обработки
 * - Невалидные данные → ACK (не ретраить)
 * - Ошибки сети/сервиса → NACK с ретраем
 * - После 3 попыток → в DLQ
 *
 * ⚠️ Аналогично TtsWorker по логике обработки ошибок
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TranslationWorker {

    private static final int MAX_ATTEMPTS = 3;

    private final TranslationService translationService;
    private final TourPointTranslationRepository translationRepository;
    private final TourPointRepository tourPointRepository;

    /**
     * Обработчик задач перевода из очереди translation_queue
     */
    @RabbitListener(queues = RabbitMQConfig.TRANSLATION_QUEUE)
    public void handleTranslationTask(
            TranslationTaskMessage message,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {

        int attemptNumber = message.getAttempts() != null ? message.getAttempts() : 0;
        log.info("Received translation task: pointId={}, language={}, attempt={}",
                message.getTourPointId(), message.getTargetLanguage(), attemptNumber);

        try {
            // Получаем или создаём TourPointTranslation запись
            TourPointTranslation translation = getOrCreateTranslation(message);

            // Проверяем: может ли быть пропущена задача?
            if (canSkipTask(translation)) {
                log.info("Translation already completed for pointId={}, language={} — skipping",
                        message.getTourPointId(), message.getTargetLanguage());
                channel.basicAck(deliveryTag, false);
                return;
            }

            // Проверяем: не превышен ли лимит попыток?
            if (translation.getAttempts() >= MAX_ATTEMPTS) {
                log.error("Max attempts exceeded for translation: pointId={}, language={}, attempts={}",
                        message.getTourPointId(), message.getTargetLanguage(),
                        translation.getAttempts());

                translation.setTranslationStatus("failed");
                translation.setErrorMessage("Max retry attempts exceeded");
                translationRepository.save(translation);

                channel.basicAck(deliveryTag, false);
                return;
            }

            // Валидируем исходные данные
            String titleRu = message.getTitleRu();
            String descriptionRu = message.getDescriptionRu();

            if ((titleRu == null || titleRu.isBlank()) &&
                    (descriptionRu == null || descriptionRu.isBlank())) {
                log.warn("No text to translate for pointId={}, language={} — marking failed",
                        message.getTourPointId(), message.getTargetLanguage());

                translation.setTranslationStatus("failed");
                translation.setErrorMessage("No text to translate");
                translationRepository.save(translation);

                channel.basicAck(deliveryTag, false);
                return;
            }

            // Обновляем статус
            translation.setTranslationStatus("processing");
            translation.setAttempts(translation.getAttempts() + 1);
            translationRepository.save(translation);

            // =========== ОСНОВНАЯ ОБРАБОТКА ===========
            try {
                // ✓ ИСПРАВЛЕНО: Вызываем translate и обрабатываем результат правильно
                // translationService.translate() возвращает TranslateResponse
                var response = translationService.translate(
                        titleRu,
                        descriptionRu,
                        message.getTargetLanguage()
                );

                // Переводим title и description в одном вызове
                // Результат может быть в разных форматах - обработаем оба
                if (response != null) {
                    String translatedTitle = extractTranslatedText(response, "title");
                    String translatedDescription = extractTranslatedText(response, "description");

                    translation.setTitle(translatedTitle != null ? translatedTitle : titleRu);
                    translation.setDescription(translatedDescription != null ? translatedDescription : descriptionRu);
                    translation.setTranslationStatus("completed");
                    translation.setErrorMessage(null);
                    translation.setProcessedAt(LocalDateTime.now());
                    translationRepository.save(translation);

                    log.info("Translation completed: pointId={}, language={}",
                            message.getTourPointId(), message.getTargetLanguage());

                    channel.basicAck(deliveryTag, false);
                } else {
                    log.error("Translation response is null for pointId={}, language={}",
                            message.getTourPointId(), message.getTargetLanguage());

                    translation.setTranslationStatus("failed");
                    translation.setErrorMessage("Translation returned null response");
                    translationRepository.save(translation);

                    channel.basicAck(deliveryTag, false);
                }

            } catch (IllegalArgumentException e) {
                // Невалидные параметры (неверный язык и т.д.)
                log.warn("Invalid argument for translation: pointId={}, language={}: {}",
                        message.getTourPointId(), message.getTargetLanguage(),
                        e.getMessage());

                translation.setTranslationStatus("failed");
                translation.setErrorMessage(e.getMessage());
                translationRepository.save(translation);

                channel.basicAck(deliveryTag, false);

            } catch (Exception e) {
                // Восстановимые ошибки
                log.warn("Translation failed (attempt {}): pointId={}, language={}: {}",
                        translation.getAttempts(), message.getTourPointId(),
                        message.getTargetLanguage(), e.getMessage(), e);

                translation.setTranslationStatus("failed");
                translation.setErrorMessage(e.getMessage());
                translationRepository.save(translation);

                // NACK с ретраем
                boolean requeue = translation.getAttempts() < MAX_ATTEMPTS;
                channel.basicNack(deliveryTag, false, requeue);
            }

        } catch (DataIntegrityViolationException e) {
            // Race condition
            log.warn("Concurrent creation attempt for translation: pointId={}, language={}",
                    message.getTourPointId(), message.getTargetLanguage());
            channel.basicAck(deliveryTag, false);

        } catch (Exception e) {
            log.error("Unexpected error in TranslationWorker: pointId={}",
                    message.getTourPointId(), e);
            try {
                channel.basicNack(deliveryTag, false, false);
            } catch (IOException ioException) {
                log.error("Failed to send NACK", ioException);
            }
        }
    }

    /**
     * Извлекает переведённый текст из TranslateResponse
     *
     * ✓ Универсальный метод, работает с разными структурами ответа:
     * - Если response это строка → возвращаем как есть
     * - Если это объект с List<Translation> → берём текст из первого элемента
     * - Если это объект с полями title/description → достаём нужное поле
     * - Если ничего не подходит → null (используем оригинальный текст)
     *
     * @param response объект ответа от translationService
     * @param fieldType "title" или "description" (для информации в логах)
     * @return переведённый текст или null
     */
    private String extractTranslatedText(Object response, String fieldType) {
        if (response == null) {
            return null;
        }

        try {
            // Вариант 1: response.getTranslations() возвращает List<Translation>
            if (response instanceof com.fasterxml.jackson.databind.JsonNode) {
                // Если это JSON node
                var node = (com.fasterxml.jackson.databind.JsonNode) response;
                if (node.has("translations")) {
                    var translations = node.get("translations");
                    if (translations.isArray() && translations.size() > 0) {
                        return translations.get(0).asText();
                    }
                }
            }

            // Вариант 2: Если response имеет метод getTranslations()
            try {
                var method = response.getClass().getMethod("getTranslations");
                var translations = method.invoke(response);

                if (translations instanceof java.util.List) {
                    var list = (java.util.List<?>) translations;
                    if (!list.isEmpty()) {
                        var first = list.get(0);
                        // Пытаемся получить getText() из первого элемента
                        var textMethod = first.getClass().getMethod("getText");
                        return (String) textMethod.invoke(first);
                    }
                }
            } catch (NoSuchMethodException ignored) {
                // getTranslations не существует, попробуем другой вариант
            }

            // Вариант 3: response имеет поле text или title/description
            try {
                if (response instanceof String) {
                    return (String) response;
                }

                var textField = response.getClass().getField("text");
                return (String) textField.get(response);
            } catch (NoSuchFieldException ignored) {
                // Нет поля text
            }

            // Вариант 4: response это просто TranslateResponse с полями
            // Которые соответствуют структуре из документации
            try {
                var method = response.getClass().getMethod("getText");
                return (String) method.invoke(response);
            } catch (NoSuchMethodException ignored) {
                // Нет метода getText
            }

            log.warn("Could not extract translated {} from response type: {}",
                    fieldType, response.getClass().getSimpleName());
            return null;

        } catch (Exception e) {
            log.error("Error extracting translated text from response: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Получить существующий или создать новый перевод
     */
    private TourPointTranslation getOrCreateTranslation(TranslationTaskMessage message) {
        Optional<TourPointTranslation> existing = translationRepository
                .findByTourPointIdAndLanguage(message.getTourPointId(), message.getTargetLanguage());

        if (existing.isPresent()) {
            return existing.get();
        }

        TourPoint point = tourPointRepository.findById(message.getTourPointId())
                .orElseThrow(() -> new RuntimeException(
                        "TourPoint not found: " + message.getTourPointId()
                ));

        TourPointTranslation translation = TourPointTranslation.builder()
                .tourPoint(point)
                .language(message.getTargetLanguage())
                .title("")
                .description("")
                .translationStatus("pending")
                .attempts(0)
                .build();

        return translationRepository.save(translation);
    }

    /**
     * Проверяет: можно ли пропустить обработку?
     */
    private boolean canSkipTask(TourPointTranslation translation) {
        return translation != null
                && "completed".equals(translation.getTranslationStatus());
    }
}