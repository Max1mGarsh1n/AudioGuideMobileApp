package ru.com.audioguidemobileappbackend.tts.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AudioResult {
    private String fileUrl;
    private Long fileSizeBytes;
    private Integer durationSeconds;
}
