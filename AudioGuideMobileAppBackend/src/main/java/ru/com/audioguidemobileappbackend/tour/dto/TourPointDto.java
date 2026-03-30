package ru.com.audioguidemobileappbackend.tour.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TourPointDto {
    private Long id;
    private Integer sequenceNumber;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private Integer triggerRadiusMeters;
    private String title;
    private String description;
    private String imageUrl;
    private String audioUrl;
    private Boolean isVisited;

    private List<String> images;
}
