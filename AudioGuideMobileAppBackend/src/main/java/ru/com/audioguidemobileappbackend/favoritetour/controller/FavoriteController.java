package ru.com.audioguidemobileappbackend.favoritetour.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.com.audioguidemobileappbackend.favoritetour.service.FavoriteService;
import ru.com.audioguidemobileappbackend.tour.dto.TourDto;
import ru.com.audioguidemobileappbackend.user.entity.User;

import java.util.List;

@RestController
@RequestMapping("/favorites")
@RequiredArgsConstructor
public class FavoriteController {

    private final FavoriteService favoriteService;

    @PostMapping("/tours/{tourId}")
    public ResponseEntity<Void> addToFavorites(
            @PathVariable Long tourId,
            @AuthenticationPrincipal User user
    ) {
        favoriteService.addToFavorites(tourId, user.getId());
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/tours/{tourId}")
    public ResponseEntity<Void> removeFromFavorites(
            @PathVariable Long tourId,
            @AuthenticationPrincipal User user
    ) {
        favoriteService.removeFromFavorites(tourId, user.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/tours")
    public ResponseEntity<List<TourDto>> getFavoriteTours(@AuthenticationPrincipal User user) {
        List<TourDto> tours = favoriteService.getFavoriteTours(user.getId());
        return ResponseEntity.ok(tours);
    }
}
