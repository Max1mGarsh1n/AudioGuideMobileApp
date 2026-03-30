package ru.com.audioguidemobileappbackend.favoritetour.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.com.audioguidemobileappbackend.exception.TourNotFoundException;
import ru.com.audioguidemobileappbackend.exception.UserNotFoundException;
import ru.com.audioguidemobileappbackend.favoritetour.repository.FavoriteTourRepository;
import ru.com.audioguidemobileappbackend.tour.repository.TourRepository;
import ru.com.audioguidemobileappbackend.tour.service.TourService;
import ru.com.audioguidemobileappbackend.tour.dto.TourDto;
import ru.com.audioguidemobileappbackend.favoritetour.entity.FavoriteTour;
import ru.com.audioguidemobileappbackend.tour.entity.Tour;
import ru.com.audioguidemobileappbackend.user.entity.User;
import ru.com.audioguidemobileappbackend.user.repository.UserRepository;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FavoriteService {

    private final FavoriteTourRepository favoriteTourRepository;
    private final TourRepository tourRepository;
    private final UserRepository userRepository;
    private final TourService tourService;

    @Transactional
    public void addToFavorites(Long tourId, Long userId) {
        if (favoriteTourRepository.existsByUserIdAndTourId(userId, tourId)) {
            return;
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));

        Tour tour = tourRepository.findById(tourId)
                .orElseThrow(() -> new TourNotFoundException(tourId));

        favoriteTourRepository.save(
                FavoriteTour.builder().user(user).tour(tour).build()
        );

        tourRepository.save(tour);
    }

    @Transactional
    public void removeFromFavorites(Long tourId, Long userId) {
        if (!favoriteTourRepository.existsByUserIdAndTourId(userId, tourId)) {
            return; // Не было в избранном — идемпотентно
        }

        favoriteTourRepository.deleteByUserIdAndTourId(userId, tourId);
    }

    @Transactional(readOnly = true)
    public List<TourDto> getFavoriteTours(Long userId) {
        String language = userRepository.findById(userId)
                .map(User::getPreferredLanguage)
                .orElse("ru");

        return favoriteTourRepository.findByUserId(userId).stream()
                .map(fav -> tourService.getTourById(fav.getTour().getId(), userId, language))
                .collect(Collectors.toList());
    }
}
