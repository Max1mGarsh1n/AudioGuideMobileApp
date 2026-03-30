package ru.com.audioguidemobileappbackend.activetour.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import ru.com.audioguidemobileappbackend.activetour.entity.ActiveTour;

import java.util.Optional;

@Repository
public interface ActiveTourRepository extends JpaRepository<ActiveTour, Long> {

    Optional<ActiveTour> findByUserIdAndCompletedAtIsNull(Long userId);

    Page<ActiveTour> findByUserIdAndCompletedAtIsNotNullOrderByCompletedAtDesc(
            Long userId,
            Pageable pageable
    );

    long countByUserIdAndCompletedAtIsNotNull(Long userId);
}
