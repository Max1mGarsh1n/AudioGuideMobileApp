package ru.com.audioguidemobileappbackend.tour.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import ru.com.audioguidemobileappbackend.user.dto.UserDto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TourDto {
    private Long id;
    private String title;
    private String description;
    private String city;
    private Integer durationMinutes;
    private BigDecimal distanceKm;
    private String coverImageUrl;
    private Integer pointsCount;
    private Boolean isFavorite;
    private UserDto creator;
    private Integer viewsCount;
    private LocalDateTime createdAt;
    private List<TourPointDto> points;
}
