package ru.com.audioguidemobileappbackend.tour.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ru.com.audioguidemobileappbackend.audio.entity.AudioFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "tour_points")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TourPoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tour_id", nullable = false)
    private Tour tour;

    @Column(name = "sequence_number")
    private Integer sequenceNumber;

    @Column(nullable = false, precision = 10, scale = 8)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 11, scale = 8)
    private BigDecimal longitude;

    @Column(name = "trigger_radius_meters")
    private Integer triggerRadiusMeters = 50;

    @Column(name = "title_ru", length = 255)
    private String titleRu;

    @Column(name = "description_ru", columnDefinition = "TEXT")
    private String descriptionRu;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // НОВЫЕ связи
    @Builder.Default
    @OneToMany(mappedBy = "tourPoint", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<TourPointTranslation> translations = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "tourPoint", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AudioFile> audioFiles = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public TourPointTranslation getTranslation(String language) {
        return translations.stream()
                .filter(t -> t.getLanguage().equals(language))
                .findFirst()
                .orElse(null);
    }

    public AudioFile getAudioFile(String language) {
        return audioFiles.stream()
                .filter(a -> a.getLanguage().equals(language))
                .findFirst()
                .orElse(null);
    }
}
