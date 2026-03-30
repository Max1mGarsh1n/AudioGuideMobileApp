package ru.com.audioguidemobileappbackend.activetour.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.com.audioguidemobileappbackend.activetour.dto.ActiveTourDto;
import ru.com.audioguidemobileappbackend.user.entity.User;
import ru.com.audioguidemobileappbackend.activetour.service.ActiveTourService;

import java.util.List;

@RestController
@RequestMapping("/active-tours")
@RequiredArgsConstructor
public class ActiveTourController {

    private final ActiveTourService activeTourService;

    @PostMapping("/start/{tourId}")
    public ResponseEntity<ActiveTourDto> startTour(
            @PathVariable Long tourId,
            @AuthenticationPrincipal User user
    ) {
        ActiveTourDto activeTour = activeTourService.startTour(tourId, user.getId());
        return ResponseEntity.ok(activeTour);
    }

    @GetMapping("/current")
    public ResponseEntity<ActiveTourDto> getActiveTour(@AuthenticationPrincipal User user) {
        ActiveTourDto activeTour = activeTourService.getActiveTour(user.getId());

        if (activeTour == null) {
            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.ok(activeTour);
    }

    @PostMapping("/{activeTourId}/visit/{pointId}")
    public ResponseEntity<ActiveTourDto> markPointVisited(
            @PathVariable Long activeTourId,
            @PathVariable Long pointId,
            @AuthenticationPrincipal User user
    ) {
        ActiveTourDto activeTour = activeTourService.markPointVisited(activeTourId, pointId, user.getId());
        return ResponseEntity.ok(activeTour);
    }

    @PostMapping("/{activeTourId}/complete")
    public ResponseEntity<Void> completeTour(
            @PathVariable Long activeTourId,
            @AuthenticationPrincipal User user
    ) {
        activeTourService.completeTour(activeTourId, user.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/history")
    public ResponseEntity<Page<ActiveTourDto>> getTourHistory(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, size);
        List<ActiveTourDto> history = activeTourService.getTourHistory(user.getId(), pageable);
        return ResponseEntity.ok(new PageImpl<>(history, pageable, history.size()));
    }
}
