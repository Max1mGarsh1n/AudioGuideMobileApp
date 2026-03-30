package ru.com.audioguidemobileappbackend.audio.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Сообщение в audio.queue.
 * Воркер сгенерирует аудио через SpeechKit и сохранит в YOS.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AudioTaskMessage {
    private Long tourPointId;
    private String language;
    private String textToSynthesize;
    @Builder.Default
    private Integer attempts = 0;
}
