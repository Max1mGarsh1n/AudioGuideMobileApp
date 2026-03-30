package ru.com.audioguidemobileappbackend.translation.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import ru.com.audioguidemobileappbackend.tour.entity.TourPointTranslation;

import java.util.List;
import java.util.Optional;

@Repository
public interface TourPointTranslationRepository extends JpaRepository<TourPointTranslation, Long> {

    Optional<TourPointTranslation> findByTourPointIdAndLanguage(Long tourPointId, String language);

    List<TourPointTranslation> findByTourPointId(Long tourPointId);

    @Query("SELECT t FROM TourPointTranslation t WHERE t.translationStatus = 'pending' ORDER BY t.createdAt ASC")
    List<TourPointTranslation> findPendingTranslations();

    boolean existsByTourPointIdAndLanguage(Long tourPointId, String language);
}
