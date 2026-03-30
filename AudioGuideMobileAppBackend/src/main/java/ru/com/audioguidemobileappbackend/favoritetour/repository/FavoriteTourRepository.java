package ru.com.audioguidemobileappbackend.favoritetour.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import ru.com.audioguidemobileappbackend.favoritetour.entity.FavoriteTour;

import java.util.List;
import java.util.Optional;

@Repository
public interface FavoriteTourRepository extends JpaRepository<FavoriteTour, Long> {
    List<FavoriteTour> findByUserId(Long userId);
    Optional<FavoriteTour> findByUserIdAndTourId(Long userId, Long tourId);
    boolean existsByUserIdAndTourId(Long userId, Long tourId);
    void deleteByUserIdAndTourId(Long userId, Long tourId);
    long countByUserId(Long userId);
}
