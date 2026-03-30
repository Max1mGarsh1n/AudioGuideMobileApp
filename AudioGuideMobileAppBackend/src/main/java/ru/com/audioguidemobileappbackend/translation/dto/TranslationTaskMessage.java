package ru.com.audioguidemobileappbackend.translation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Сообщение в translation.queue.
 * Воркер переведёт точку на нужный язык и затем положит AudioTaskMessage в audio.queue.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TranslationTaskMessage {
    private Long tourPointId;
    private String targetLanguage;   // "en", "de", "zh" и т.д.
    private String titleRu;          // Оригинальный текст для перевода
    private String descriptionRu;
    @Builder.Default
    private Integer attempts = 0;
}
