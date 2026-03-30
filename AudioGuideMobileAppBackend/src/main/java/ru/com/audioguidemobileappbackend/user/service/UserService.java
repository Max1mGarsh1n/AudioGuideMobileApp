package ru.com.audioguidemobileappbackend.user.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.com.audioguidemobileappbackend.audio.SupportedLanguages;
import ru.com.audioguidemobileappbackend.activetour.repository.ActiveTourRepository;
import ru.com.audioguidemobileappbackend.favoritetour.repository.FavoriteTourRepository;
import ru.com.audioguidemobileappbackend.tour.repository.TourRepository;
import ru.com.audioguidemobileappbackend.user.dto.UpdateUserRequest;
import ru.com.audioguidemobileappbackend.user.dto.UserDto;
import ru.com.audioguidemobileappbackend.user.dto.UserStatsDto;
import ru.com.audioguidemobileappbackend.user.entity.User;
import ru.com.audioguidemobileappbackend.user.repository.UserRepository;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final TourRepository tourRepository;
    private final ActiveTourRepository activeTourRepository;
    private final FavoriteTourRepository favoriteTourRepository;

    @Transactional(readOnly = true)
    public UserDto getCurrentUser(Long userId) {
        log.debug("Fetching user data from DB for ID: {}", userId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> {
                    log.error("User with ID {} not found in database", userId);
                    return new RuntimeException("User not found");
                });

        return UserDto.builder()
                .id(user.getId())
                .email(user.getEmail())
                .preferredLanguage(user.getPreferredLanguage())
                .build();
    }

    @Transactional
    public UserDto updateUser(Long userId, UpdateUserRequest request) {
        log.info("Updating user ID: {}. New language: {}", userId, request.getPreferredLanguage());
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (request.getPreferredLanguage() != null) {
            if (!SupportedLanguages.isSupported(request.getPreferredLanguage())) {
                throw new RuntimeException("Unsupported language: " + request.getPreferredLanguage());
            }
            user.setPreferredLanguage(request.getPreferredLanguage());
        }

        user = userRepository.save(user);
        log.info("User ID {} successfully updated", userId);

        return UserDto.builder()
                .id(user.getId())
                .email(user.getEmail())
                .preferredLanguage(user.getPreferredLanguage())
                .build();
    }

    @Transactional(readOnly = true)
    public UserStatsDto getUserStats(Long userId) {
        log.debug("Calculating stats for user ID: {}", userId);

        long createdToursCount = tourRepository.countByCreatorId(userId);
        long completedToursCount = activeTourRepository.countByUserIdAndCompletedAtIsNotNull(userId);
        long favoriteToursCount = favoriteTourRepository.countByUserId(userId);

        log.info("Stats for user {}: created={}, completed={}, favorites={}",
                userId, createdToursCount, completedToursCount, favoriteToursCount);

        return UserStatsDto.builder()
                .createdToursCount(createdToursCount)
                .completedToursCount(completedToursCount)
                .favoriteToursCount(favoriteToursCount)
                .build();
    }
}
