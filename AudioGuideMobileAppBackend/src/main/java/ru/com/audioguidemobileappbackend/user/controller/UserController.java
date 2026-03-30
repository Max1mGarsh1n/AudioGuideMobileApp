package ru.com.audioguidemobileappbackend.user.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.com.audioguidemobileappbackend.user.dto.UpdateUserRequest;
import ru.com.audioguidemobileappbackend.user.entity.User;
import ru.com.audioguidemobileappbackend.user.dto.UserDto;
import ru.com.audioguidemobileappbackend.user.service.UserService;
import ru.com.audioguidemobileappbackend.user.dto.UserStatsDto;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@Slf4j
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public ResponseEntity<UserDto> getCurrentUser(@AuthenticationPrincipal User user) {
        log.info("REST request to get profile for user ID: {}", user.getId());
        UserDto userDto = userService.getCurrentUser(user.getId());
        return ResponseEntity.ok(userDto);
    }

    @PutMapping("/me")
    public ResponseEntity<UserDto> updateUser(
            @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal User user
    ) {
        log.info("REST request to update profile for user ID: {}", user.getId());
        UserDto userDto = userService.updateUser(user.getId(), request);
        return ResponseEntity.ok(userDto);
    }

    @GetMapping("/me/stats")
    public ResponseEntity<UserStatsDto> getUserStats(@AuthenticationPrincipal User user) {
        log.debug("REST request to get stats for user ID: {}", user.getId());
        UserStatsDto stats = userService.getUserStats(user.getId());
        return ResponseEntity.ok(stats);
    }
}
