package ru.com.audioguidemobileappbackend.tour.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.com.audioguidemobileappbackend.tour.dto.TourSearchRequest;
import ru.com.audioguidemobileappbackend.tour.service.TourService;
import ru.com.audioguidemobileappbackend.tour.dto.CreateTourRequest;
import ru.com.audioguidemobileappbackend.tour.dto.TourDto;
import ru.com.audioguidemobileappbackend.user.entity.User;
import ru.com.audioguidemobileappbackend.user.repository.UserRepository;

import java.util.List;

@RestController
@RequestMapping("/tours")
@RequiredArgsConstructor
public class TourController {

    private final TourService tourService;
    private final UserRepository userRepository;

    @GetMapping
    public ResponseEntity<Page<TourDto>> searchTours(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "recent") String sortBy,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        Long userId = null;
        if (userDetails != null) {
            User user = userRepository.findByEmail(userDetails.getUsername()).orElse(null);
            if (user != null) {
                userId = user.getId();
            }
        }

        TourSearchRequest searchRequest = TourSearchRequest.builder()
                .query(query)
                .city(city)
                .sortBy(sortBy)
                .page(page)
                .size(size)
                .build();

        Page<TourDto> result = tourService.searchTours(searchRequest, userId);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/suggestions")
    public ResponseEntity<List<TourDto>> getTourSuggestions(
            @RequestParam String query,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        Long userId = null;
        if (userDetails != null) {
            User user = userRepository.findByEmail(userDetails.getUsername()).orElse(null);
            if (user != null) {
                userId = user.getId();
            }
        }

        List<TourDto> suggestions = tourService.getTourSuggestions(query, userId);
        return ResponseEntity.ok(suggestions);
    }

    @GetMapping("/{tourId}")
    public ResponseEntity<TourDto> getTourById(
            @PathVariable Long tourId,
            @RequestParam(defaultValue = "ru") String language,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        Long userId = null;
        if (userDetails != null) {
            User user = userRepository.findByEmail(userDetails.getUsername()).orElse(null);
            if (user != null) {
                userId = user.getId();
            }
        }

        TourDto tour = tourService.getTourById(tourId, userId, language);
        return ResponseEntity.ok(tour);
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<TourDto> createTour(
            @RequestBody CreateTourRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("User not found"));

        TourDto createdTour = tourService.createTour(request, user.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(createdTour);
    }

    /**
     * Получить мои туры (только авторизованные)
     */
    @GetMapping("/my")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<TourDto>> getMyTours(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("User not found"));

        List<TourDto> myTours = tourService.getMyTours(user.getId());
        return ResponseEntity.ok(myTours);
    }

    /**
     * Удалить тур (только авторизованные, только создатель)
     */
    @DeleteMapping("/{tourId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> deleteTour(
            @PathVariable Long tourId,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("User not found"));

        tourService.deleteTour(tourId, user.getId());
        return ResponseEntity.noContent().build();
    }
}
