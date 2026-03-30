package ru.com.audioguidemobileappbackend.tour.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.com.audioguidemobileappbackend.audio.entity.AudioFile;
import ru.com.audioguidemobileappbackend.exception.ForbiddenException;
import ru.com.audioguidemobileappbackend.exception.TourNotFoundException;
import ru.com.audioguidemobileappbackend.exception.UserNotFoundException;
import ru.com.audioguidemobileappbackend.favoritetour.repository.FavoriteTourRepository;
import ru.com.audioguidemobileappbackend.tour.dto.CreateTourPointRequest;
import ru.com.audioguidemobileappbackend.tour.dto.CreateTourRequest;
import ru.com.audioguidemobileappbackend.tour.dto.TourDto;
import ru.com.audioguidemobileappbackend.tour.dto.TourPointDto;
import ru.com.audioguidemobileappbackend.tour.dto.TourSearchRequest;
import ru.com.audioguidemobileappbackend.tour.entity.Tour;
import ru.com.audioguidemobileappbackend.tour.entity.TourPoint;
import ru.com.audioguidemobileappbackend.tour.entity.TourPointTranslation;
import ru.com.audioguidemobileappbackend.tour.repository.TourRepository;
import ru.com.audioguidemobileappbackend.user.entity.User;
import ru.com.audioguidemobileappbackend.user.dto.UserDto;
import ru.com.audioguidemobileappbackend.user.repository.UserRepository;
import ru.com.audioguidemobileappbackend.storage.service.StorageService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TourService {
    private static final double WALKING_SPEED_KM_PER_HOUR = 3.0;
    private static final int SUGGESTIONS_LIMIT = 10;

    private final StorageService storageService;
    private final TourRepository tourRepository;
    private final FavoriteTourRepository favoriteTourRepository;
    private final UserRepository userRepository;

    /**
     * Улучшенный поиск туров с поддержкой:
     * - Поиска по названию и описанию
     * - Фильтрации по городу
     * - Сортировки
     * - Постраничной выдачи
     */
    @Transactional(readOnly = true)
    public Page<TourDto> searchTours(
            TourSearchRequest searchRequest,
            Long userId
    ) {
        // Определяем сортировку на основе sortBy параметра
        Sort sort = determineSortOrder(searchRequest.getSortBy());
        Pageable pageable = PageRequest.of(searchRequest.getPage(), searchRequest.getSize(), sort);

        // Выполняем поиск в зависимости от параметров
        Page<Tour> tours = executeSearch(searchRequest, pageable);

        // Определяем язык пользователя
        String language = "ru";
        if (userId != null) {
            User user = userRepository.findById(userId).orElse(null);
            if (user != null) {
                language = user.getPreferredLanguage();
            }
        }

        String finalLanguage = language;
        return tours.map(tour -> mapToDto(tour, userId, false, finalLanguage));
    }

    /**
     * Поиск туров по городу и сортировке (для обратной совместимости)
     */
    @Transactional(readOnly = true)
    public Page<TourDto> searchTours(
            String city,
            String sortBy,
            int page,
            int size,
            Long userId
    ) {
        TourSearchRequest request = TourSearchRequest.builder()
                .city(city)
                .sortBy(sortBy != null ? sortBy : "recent")
                .page(page)
                .size(size)
                .build();

        return searchTours(request, userId);
    }

    /**
     * Получить подсказки (suggestions) туров при вводе в поиск
     * Возвращает максимум SUGGESTIONS_LIMIT самых релевантных туров
     */
    @Transactional(readOnly = true)
    public List<TourDto> getTourSuggestions(String query, Long userId) {
        if (query == null || query.trim().isEmpty()) {
            return List.of();
        }

        String trimmedQuery = query.trim();

        // Ищем туры по названию и описанию, сортируем по популярности
        Pageable pageable = PageRequest.of(0, SUGGESTIONS_LIMIT,
                Sort.by("viewsCount").descending());

        Page<Tour> results = tourRepository.searchByTitleOrDescription(trimmedQuery, pageable);

        // Определяем язык пользователя
        String language = "ru";
        if (userId != null) {
            User user = userRepository.findById(userId).orElse(null);
            if (user != null) {
                language = user.getPreferredLanguage();
            }
        }

        String finalLanguage = language;
        return results.getContent().stream()
                .map(tour -> mapToDto(tour, userId, false, finalLanguage))
                .collect(Collectors.toList());
    }

    /**
     * Получить конкретный тур по ID
     */
    @Transactional(readOnly = true)
    public TourDto getTourById(Long tourId, Long userId, String language) {
        Tour tour = tourRepository.findById(tourId)
                .orElseThrow(() -> new TourNotFoundException(tourId));

        boolean isCreator = isCreator(tour, userId);

        if (!tour.getIsPublic() && !isCreator) {
            throw new ForbiddenException("This tour is private");
        }

        // Увеличиваем счётчик просмотров АТОМАРНО (если не создатель)
        if (!isCreator) {
            tourRepository.incrementViewsCount(tourId);
            tour.setViewsCount(tour.getViewsCount() + 1);
        }

        return mapToDto(tour, userId, true, language);
    }

    /**
     * Создать новый тур
     */
    @Transactional
    public TourDto createTour(CreateTourRequest request, Long userId) {
        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));

        Tour tour = Tour.builder()
                .titleRu(request.getTitle())
                .descriptionRu(request.getDescription())
                .city(request.getCity())
                .coverImageUrl(request.getCoverImageUrl())
                .isPublic(request.getIsPublic() != null ? request.getIsPublic() : true)
                .isActive(true)
                .creator(creator)
                .viewsCount(0)
                .build();

        tour = tourRepository.save(tour);

        // Создаём точки
        int sequenceNumber = 1;
        for (CreateTourPointRequest pointRequest : request.getPoints()) {
            TourPoint point = TourPoint.builder()
                    .tour(tour)
                    .sequenceNumber(sequenceNumber++)
                    .latitude(pointRequest.getLatitude())
                    .longitude(pointRequest.getLongitude())
                    .triggerRadiusMeters(pointRequest.getTriggerRadiusMeters() != null
                            ? pointRequest.getTriggerRadiusMeters()
                            : 50)
                    .titleRu(pointRequest.getTitle())
                    .descriptionRu(pointRequest.getDescription())
                    .imageUrl(pointRequest.getImageUrl())
                    .build();

            tour.getPoints().add(point);
        }

        // Считаем дистанцию и время
        tour.setDistanceKm(calculateRouteDistance(tour.getPoints()));
        tour.setDurationMinutes(calculateDurationMinutes(tour.getDistanceKm()));

        tour = tourRepository.save(tour);

        try {
            moveTourFilesToPermanentStorage(tour);
        } catch (Exception e) {
            log.error("Failed to move tour files to permanent storage for tourId: {}", tour.getId(), e);
        }

        log.info("Created tour {} with {} points by user {}",
                tour.getId(), tour.getPoints().size(), userId);

        return mapToDto(tour, userId, true, "ru");
    }

    /**
     * Получить мои туры
     */
    @Transactional(readOnly = true)
    public List<TourDto> getMyTours(Long userId) {
        List<Tour> tours = tourRepository.findByCreatorId(userId);

        return tours.stream()
                .map(tour -> mapToDto(tour, userId, false, "ru"))
                .collect(Collectors.toList());
    }

    /**
     * Удалить тур
     */
    @Transactional
    public void deleteTour(Long tourId, Long userId) {
        Tour tour = tourRepository.findById(tourId)
                .orElseThrow(() -> new TourNotFoundException(tourId));

        if (!tour.getCreator().getId().equals(userId)) {
            throw new ForbiddenException("You don't have permission to delete this tour");
        }

        try {
            storageService.deleteTourFiles(tourId);
        } catch (Exception e) {
            log.error("Failed to delete tour files for tourId: {}", tourId, e);
        }

        log.info("Tour {} soft deleted by user {}", tourId, userId);
    }

    // ===== ПРИВАТНЫЕ МЕТОДЫ =====

    /**
     * Определяет порядок сортировки на основе параметра sortBy
     */
    private Sort determineSortOrder(String sortBy) {
        return switch (sortBy != null ? sortBy : "recent") {
            case "popular" -> Sort.by("viewsCount").descending();
            case "views" -> Sort.by("viewsCount").descending();
            case "distance" -> Sort.by("distanceKm").ascending();
            case "duration" -> Sort.by("durationMinutes").ascending();
            default -> Sort.by("createdAt").descending();
        };
    }

    /**
     * Выполняет поиск с учётом всех параметров
     */
    private Page<Tour> executeSearch(TourSearchRequest request, Pageable pageable) {
        String query = request.getQuery() != null ? request.getQuery().trim() : null;
        String city = request.getCity() != null ? request.getCity().trim() : null;

        // Если оба параметра пусты
        if ((query == null || query.isEmpty()) && (city == null || city.isEmpty())) {
            return tourRepository.findByIsActiveTrueAndIsPublicTrue(pageable);
        }

        // Если только город
        if ((query == null || query.isEmpty()) && city != null && !city.isEmpty()) {
            return tourRepository.findByIsActiveTrueAndIsPublicTrueAndCityContainingIgnoreCase(city, pageable);
        }

        // Если только поисковый запрос
        if (query != null && !query.isEmpty() && (city == null || city.isEmpty())) {
            return tourRepository.searchByTitleOrDescription(query, pageable);
        }

        // Если оба параметра присутствуют
        return tourRepository.searchWithFilters(query, city, pageable);
    }

    /**
     * Рассчитывает время маршрута
     */
    private int calculateDurationMinutes(BigDecimal distanceKm) {
        if (distanceKm == null || distanceKm.compareTo(BigDecimal.ZERO) == 0) {
            return 0;
        }
        double hours = distanceKm.doubleValue() / WALKING_SPEED_KM_PER_HOUR;
        return (int) Math.round(hours * 60);
    }

    /**
     * Рассчитывает суммарную длину маршрута по формуле Хаверсина
     */
    private BigDecimal calculateRouteDistance(List<TourPoint> points) {
        if (points == null || points.size() < 2) {
            return BigDecimal.ZERO;
        }

        double totalMeters = 0;
        List<TourPoint> sorted = points.stream()
                .sorted(Comparator.comparing(TourPoint::getSequenceNumber))
                .collect(Collectors.toList());

        for (int i = 0; i < sorted.size() - 1; i++) {
            TourPoint a = sorted.get(i);
            TourPoint b = sorted.get(i + 1);
            totalMeters += haversineMeters(
                    a.getLatitude().doubleValue(), a.getLongitude().doubleValue(),
                    b.getLatitude().doubleValue(), b.getLongitude().doubleValue()
            );
        }

        double km = totalMeters / 1000.0;
        return BigDecimal.valueOf(km).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Формула Хаверсина для расстояния между двумя точками на земле
     */
    private double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6371000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /**
     * Проверяет, является ли пользователь создателем тура
     */
    private boolean isCreator(Tour tour, Long userId) {
        return tour.getCreator() != null
                && userId != null
                && tour.getCreator().getId().equals(userId);
    }

    /**
     * Преобразует Tour в TourDto
     */
    public TourDto mapToDto(Tour tour, Long userId, boolean includePoints, String language) {
        TourDto dto = TourDto.builder()
                .id(tour.getId())
                .title(tour.getTitleRu())
                .description(tour.getDescriptionRu())
                .city(tour.getCity())
                .durationMinutes(tour.getDurationMinutes())
                .distanceKm(tour.getDistanceKm())
                .coverImageUrl(tour.getCoverImageUrl())
                .pointsCount(tour.getPoints() != null ? tour.getPoints().size() : 0)
                .viewsCount(tour.getViewsCount())
                .createdAt(tour.getCreatedAt())
                .build();

        if (userId != null) {
            dto.setIsFavorite(favoriteTourRepository.existsByUserIdAndTourId(userId, tour.getId()));
        }

        if (tour.getCreator() != null) {
            dto.setCreator(UserDto.builder()
                    .id(tour.getCreator().getId())
                    .email(tour.getCreator().getEmail())
                    .build());
        }

        if (includePoints && tour.getPoints() != null) {
            List<TourPointDto> points = tour.getPoints().stream()
                    .sorted(Comparator.comparing(TourPoint::getSequenceNumber))
                    .map(point -> mapPointToDto(point, language))
                    .collect(Collectors.toList());
            dto.setPoints(points);
        }

        return dto;
    }

    /**
     * Преобразует TourPoint в TourPointDto
     */
    private TourPointDto mapPointToDto(TourPoint point, String language) {
        String title = point.getTitleRu();
        String description = point.getDescriptionRu();
        String audioUrl = null;

        if (!"ru".equals(language)) {
            TourPointTranslation translation = point.getTranslation(language);
            if (translation != null) {
                title = translation.getTitle();
                description = translation.getDescription();
            }

            AudioFile audioFile = point.getAudioFile(language);
            if (audioFile != null) {
                audioUrl = audioFile.getFileUrl();
            }
        } else {
            AudioFile audioFile = point.getAudioFile("ru");
            if (audioFile != null) {
                audioUrl = audioFile.getFileUrl();
            }
        }

        return TourPointDto.builder()
                .id(point.getId())
                .sequenceNumber(point.getSequenceNumber())
                .latitude(point.getLatitude())
                .longitude(point.getLongitude())
                .triggerRadiusMeters(point.getTriggerRadiusMeters())
                .title(title)
                .description(description)
                .imageUrl(point.getImageUrl())
                .audioUrl(audioUrl)
                .build();
    }

    /**
     * Перемещает файлы из temp в постоянное хранилище
     */
    private void moveTourFilesToPermanentStorage(Tour tour) {
        if (tour.getCoverImageUrl() != null && tour.getCoverImageUrl().contains("/temp/")) {
            try {
                String newCoverUrl = storageService.moveTourCoverFromTemp(
                        tour.getCoverImageUrl(),
                        tour.getId()
                );
                tour.setCoverImageUrl(newCoverUrl);
                log.info("Moved cover image for tour {}: {}", tour.getId(), newCoverUrl);
            } catch (Exception e) {
                log.error("Failed to move cover image for tour {}", tour.getId(), e);
            }
        }

        for (TourPoint point : tour.getPoints()) {
            if (point.getImageUrl() != null && point.getImageUrl().contains("/temp/")) {
                try {
                    String newImageUrl = storageService.movePointImageFromTemp(
                            point.getImageUrl(),
                            tour.getId(),
                            point.getId()
                    );
                    point.setImageUrl(newImageUrl);
                    log.info("Moved point image for point {} in tour {}: {}",
                            point.getId(), tour.getId(), newImageUrl);
                } catch (Exception e) {
                    log.error("Failed to move point image for point {} in tour {}",
                            point.getId(), tour.getId(), e);
                }
            }
        }

        tourRepository.save(tour);
    }
}