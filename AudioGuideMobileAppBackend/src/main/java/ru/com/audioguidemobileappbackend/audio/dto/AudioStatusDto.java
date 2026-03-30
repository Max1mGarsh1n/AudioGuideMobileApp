package ru.com.audioguidemobileappbackend.audio.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AudioStatusDto {

    private String status;     // pending | processing | completed | failed | translation_only
    private String audioUrl;   // при completed
    private Integer duration;  // секунды, при completed
    private String error;      // при failed
    private String title;      // при translation_only
    private String text;       // при translation_only

    public static AudioStatusDto ready(String url, Integer duration) {
        return builder().status("completed").audioUrl(url).duration(duration).build();
    }

    public static AudioStatusDto pending() {
        return builder().status("pending").build();
    }

    public static AudioStatusDto processing() {
        return builder().status("processing").build();
    }

    public static AudioStatusDto failed(String error) {
        return builder().status("failed").error(error).build();
    }

    /** Для языков без TTS — текст переведён, но аудио нет. Клиент показывает текст. */
    public static AudioStatusDto translationOnly(String title, String text) {
        return builder().status("translation_only").title(title).text(text).build();
    }
}
