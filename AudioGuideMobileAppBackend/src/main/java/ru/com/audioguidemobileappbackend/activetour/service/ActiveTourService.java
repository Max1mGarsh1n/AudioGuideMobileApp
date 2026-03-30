package ru.com.audioguidemobileappbackend.activetour.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import ru.com.audioguidemobileappbackend.activetour.dto.ActiveTourDto;
import ru.com.audioguidemobileappbackend.exception.ActiveTourAlreadyExistsException;
import ru.com.audioguidemobileappbackend.exception.ActiveTourNotFoundException;
import ru.com.audioguidemobileappbackend.exception.ForbiddenException;
import ru.com.audioguidemobileappbackend.exception.PointNotInTourException;
import ru.com.audioguidemobileappbackend.exception.TourAlreadyCompletedException;
import ru.com.audioguidemobileappbackend.exception.TourNotAvailableException;
import ru.com.audioguidemobileappbackend.exception.TourNotFoundException;
import ru.com.audioguidemobileappbackend.exception.UserNotFoundException;
import ru.com.audioguidemobileappbackend.tour.dto.TourDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.com.audioguidemobileappbackend.activetour.entity.ActiveTour;
import ru.com.audioguidemobileappbackend.tour.entity.Tour;
import ru.com.audioguidemobileappbackend.tour.entity.TourPoint;
import ru.com.audioguidemobileappbackend.user.entity.User;
import ru.com.audioguidemobileappbackend.activetour.entity.VisitedPoint;
import ru.com.audioguidemobileappbackend.activetour.repository.ActiveTourRepository;
import ru.com.audioguidemobileappbackend.tour.repository.TourRepository;
import ru.com.audioguidemobileappbackend.user.repository.UserRepository;
import ru.com.audioguidemobileappbackend.activetour.repository.VisitedPointRepository;
import ru.com.audioguidemobileappbackend.tour.service.TourService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ActiveTourService {

    private final ActiveTourRepository activeTourRepository;
    private final TourRepository tourRepository;
    private final VisitedPointRepository visitedPointRepository;
    private final UserRepository userRepository;
    private final TourService tourService;

    @Transactional
    public ActiveTourDto startTour(Long tourId, Long userId) {
        Optional<ActiveTour> existingActiveTour = activeTourRepository
                .findByUserIdAndCompletedAtIsNull(userId);

        if (existingActiveTour.isPresent()) {
            ActiveTour activeTour = existingActiveTour.get();
            log.warn("User {} attempted to start tour {} while having active tour {}",
                    userId, tourId, activeTour.getId());
            throw new ActiveTourAlreadyExistsException(
                    activeTour.getId(),
                    activeTour.getTour().getId()
            );
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));

        Tour tour = tourRepository.findById(tourId)
                .orElseThrow(() -> new TourNotFoundException(tourId));

        if (!tour.getIsActive()) {
            throw new TourNotAvailableException("Tour is not available");
        }

        boolean isCreator = tour.getCreator() != null
                && tour.getCreator().getId().equals(userId);

        if (!tour.getIsPublic() && !isCreator) {
            throw new ForbiddenException("This tour is private");
        }

        ActiveTour activeTour = ActiveTour.builder()
                .user(user)
                .tour(tour)
                .currentPointIndex(0)
                .build();

        activeTour = activeTourRepository.save(activeTour);

        log.info("Started new active tour {} for user {} on tour {}",
                activeTour.getId(), userId, tourId);

        return mapToDto(activeTour, userId);
    }

    @Transactional(readOnly = true)
    public ActiveTourDto getActiveTour(Long userId) {
        ActiveTour activeTour = activeTourRepository.findByUserIdAndCompletedAtIsNull(userId)
                .orElse(null);

        if (activeTour == null) {
            return null;
        }

        return mapToDto(activeTour, userId);
    }

    @Transactional
    public ActiveTourDto markPointVisited(Long activeTourId, Long pointId, Long userId) {
        ActiveTour activeTour = activeTourRepository.findById(activeTourId)
                .orElseThrow(() -> new ActiveTourNotFoundException(activeTourId));

        if (!activeTour.getUser().getId().equals(userId)) {
            throw new ForbiddenException("This is not your active tour");
        }

        if (activeTour.getCompletedAt() != null) {
            throw new TourAlreadyCompletedException("This tour is already completed");
        }

        boolean alreadyVisited = visitedPointRepository
                .existsByActiveTourIdAndTourPointId(activeTourId, pointId);

        if (alreadyVisited) {
            log.warn("Point {} already visited in active tour {}", pointId, activeTourId);
            return mapToDto(activeTour, userId);
        }

        TourPoint tourPoint = activeTour.getTour().getPoints().stream()
                .filter(p -> p.getId().equals(pointId))
                .findFirst()
                .orElseThrow(() -> new PointNotInTourException("Point not found in this tour"));

        visitedPointRepository.save(
                VisitedPoint.builder()
                        .activeTour(activeTour)
                        .tourPoint(tourPoint)
                        .build()
        );

        int visitedCount = visitedPointRepository.countByActiveTourId(activeTourId);
        activeTour.setCurrentPointIndex(visitedCount);
        activeTour = activeTourRepository.save(activeTour);

        return mapToDto(activeTour, userId);
    }

    @Transactional
    public void completeTour(Long activeTourId, Long userId) {
        ActiveTour activeTour = activeTourRepository.findById(activeTourId)
                .orElseThrow(() -> new ActiveTourNotFoundException(activeTourId));

        if (!activeTour.getUser().getId().equals(userId)) {
            throw new ForbiddenException("This is not your active tour");
        }

        if (activeTour.getCompletedAt() != null) {
            log.warn("Active tour {} already completed", activeTourId);
            return;
        }

        activeTour.setCompletedAt(LocalDateTime.now());
        activeTourRepository.save(activeTour);

        log.info("Active tour {} manually completed by user {}", activeTourId, userId);
    }

    @Transactional(readOnly = true)
    public List<ActiveTourDto> getTourHistory(Long userId, Pageable pageable) {
        Page<ActiveTour> completedTours = activeTourRepository
                .findByUserIdAndCompletedAtIsNotNullOrderByCompletedAtDesc(userId, pageable);

        return completedTours.stream()
                .map(tour -> mapToDto(tour, userId))
                .collect(Collectors.toList());
    }

    private ActiveTourDto mapToDto(ActiveTour activeTour, Long userId) {
        User user = activeTour.getUser();
        String language = user.getPreferredLanguage();

        TourDto tourDto = tourService.getTourById(
                activeTour.getTour().getId(),
                userId,
                language
        );

        List<Long> visitedPointIds = visitedPointRepository
                .findByActiveTourId(activeTour.getId())
                .stream()
                .map(vp -> vp.getTourPoint().getId())
                .collect(Collectors.toList());

        if (tourDto.getPoints() != null) {
            tourDto.getPoints().forEach(point -> {
                point.setIsVisited(visitedPointIds.contains(point.getId()));
            });
        }

        return ActiveTourDto.builder()
                .id(activeTour.getId())
                .tour(tourDto)
                .currentPointIndex(activeTour.getCurrentPointIndex())
                .totalPoints(activeTour.getTour().getPoints().size())
                .visitedPointsCount(visitedPointIds.size())
                .startedAt(activeTour.getStartedAt())
                .completedAt(activeTour.getCompletedAt())
                .visitedPointIds(visitedPointIds)
                .isCompleted(activeTour.getCompletedAt() != null)
                .build();
    }
}
