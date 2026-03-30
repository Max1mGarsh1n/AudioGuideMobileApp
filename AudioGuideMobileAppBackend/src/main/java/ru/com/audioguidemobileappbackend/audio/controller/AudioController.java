package ru.com.audioguidemobileappbackend.audio.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.com.audioguidemobileappbackend.audio.service.AudioService;
import ru.com.audioguidemobileappbackend.audio.dto.AudioStatusDto;
import ru.com.audioguidemobileappbackend.user.entity.User;

@RestController
@RequestMapping("/tour-points")
@RequiredArgsConstructor
public class AudioController {

    private final AudioService audioService;

    /**
     * GET /tour-points/{pointId}/audio?language=en
     *
     * Клиент вызывает когда пользователь на расстоянии PRELOAD_RADIUS от точки.
     * Если аудио готово — возвращает url.
     * Если нет — ставит задачу в очередь и возвращает status=pending.
     * Клиент поллит раз в 3-5 секунд пока не получит completed.
     */
    @GetMapping("/{pointId}/audio")
    public ResponseEntity<AudioStatusDto> getAudio(
            @PathVariable Long pointId,
            @RequestParam(defaultValue = "ru") String language,
            @AuthenticationPrincipal User user
    ) {
        AudioStatusDto status = audioService.getOrRequestAudio(pointId, language);
        return ResponseEntity.ok(status);
    }
}
