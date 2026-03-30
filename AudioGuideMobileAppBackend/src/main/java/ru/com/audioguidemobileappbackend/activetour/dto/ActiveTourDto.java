package ru.com.audioguidemobileappbackend.activetour.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import ru.com.audioguidemobileappbackend.tour.dto.TourDto;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActiveTourDto {
    private Long id;
    private TourDto tour;
    private Integer currentPointIndex;
    private Integer totalPoints;
    private Integer visitedPointsCount;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private Boolean isCompleted;
    private List<Long> visitedPointIds;
}
