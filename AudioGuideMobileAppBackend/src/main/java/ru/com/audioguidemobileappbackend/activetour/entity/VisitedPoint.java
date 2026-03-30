package ru.com.audioguidemobileappbackend.activetour.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.persistence.*;
import ru.com.audioguidemobileappbackend.tour.entity.TourPoint;

import java.time.LocalDateTime;

@Entity
@Table(name = "visited_points")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VisitedPoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "active_tour_id", nullable = false)
    private ActiveTour activeTour;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tour_point_id", nullable = false)
    private TourPoint tourPoint;

    @Column(name = "visited_at")
    private LocalDateTime visitedAt;

    @PrePersist
    protected void onCreate() {
        visitedAt = LocalDateTime.now();
    }
}
