package ru.com.audioguidemobileappbackend.tour.dto;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.validator.constraints.URL;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateTourPointRequest {

    @NotNull(message = "Latitude is required")
    @DecimalMin(value = "-90.0")
    @DecimalMax(value = "90.0")
    private BigDecimal latitude;

    @NotNull(message = "Longitude is required")
    @DecimalMin(value = "-180.0")
    @DecimalMax(value = "180.0")
    private BigDecimal longitude;

    @Positive
    private Integer triggerRadiusMeters = 50;

    @NotBlank(message = "Point title is required")
    @Size(max = 255)
    private String title;

    @Size(max = 5000)
    private String description;

    // НОВОЕ: Принимаем temp URL изображения
    @URL(message = "Invalid image URL")
    private String imageUrl;
}
