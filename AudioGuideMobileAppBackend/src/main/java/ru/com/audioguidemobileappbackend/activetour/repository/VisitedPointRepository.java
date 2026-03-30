package ru.com.audioguidemobileappbackend.activetour.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import ru.com.audioguidemobileappbackend.activetour.entity.VisitedPoint;

import java.util.List;

@Repository
public interface VisitedPointRepository extends JpaRepository<VisitedPoint, Long> {
    boolean existsByActiveTourIdAndTourPointId(Long activeTourId, Long tourPointId);

    List<VisitedPoint> findByActiveTourId(Long activeTourId);

    int countByActiveTourId(Long activeTourId);
}
