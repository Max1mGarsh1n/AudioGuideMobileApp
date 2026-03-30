package ru.com.audioguidemobileappbackend.audio.entity;

import jakarta.persistence.*;
import lombok.*;
import ru.com.audioguidemobileappbackend.tour.entity.TourPoint;

import java.time.LocalDateTime;

@Entity
@Table(name = "audio_files", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"tour_point_id", "language"})
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AudioFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tour_point_id", nullable = false)
    private TourPoint tourPoint;

    @Column(nullable = false, length = 10)
    private String language;

    @Column(name = "file_url", length = 500)
    private String fileUrl;

    @Column(length = 20)
    private String status; // pending | processing | completed | failed

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Builder.Default
    @Column(name = "attempts")
    private Integer attempts = 0;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public boolean isCompleted() {
        return "completed".equals(status);
    }

    public boolean isFailed() {
        return "failed".equals(status);
    }

    public boolean isPendingOrProcessing() {
        return "pending".equals(status) || "processing".equals(status);
    }
}