package ru.com.audioguidemobileappbackend.translation.dto;

import lombok.Data;

@Data
public class Translation {
    private String text;
    private String detectedLanguageCode;
}
