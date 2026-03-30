package ru.com.audioguidemobileappbackend.tour.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import ru.com.audioguidemobileappbackend.tour.entity.TourPoint;

import java.util.List;

@Repository
public interface TourPointRepository extends JpaRepository<TourPoint, Long> {
    List<TourPoint> findByTourIdOrderBySequenceNumberAsc(Long tourId);
    void deleteByTourId(Long tourId);
}
