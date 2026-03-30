package ru.com.audioguidemobileappbackend.user.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class UpdateUserRequest {

    @Pattern(
            regexp = "^(ru|en|es|fr|de|zh|ja|ko|ar|pt|it|tr)$",
            message = "Language must be one of: ru, en, es, fr, de, zh, ja, ko, ar, pt, it, tr"
    )
    private String preferredLanguage;
}
