package ru.com.audioguidemobileappbackend.tour.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.validator.constraints.URL;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateTourRequest {

    @NotBlank(message = "Title is required")
    private String title;

    private String description;

    private String city;

    private String coverImageUrl;

    private Boolean isPublic;

    @NotEmpty(message = "Tour must have at least one point")
    @Valid
    private List<CreateTourPointRequest> points;
}
