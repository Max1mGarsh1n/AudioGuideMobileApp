package ru.com.audioguidemobileappbackend.storage.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import ru.com.audioguidemobileappbackend.storage.service.StorageService;
import ru.com.audioguidemobileappbackend.user.entity.User;
import ru.com.audioguidemobileappbackend.storage.dto.DeleteTempFilesRequest;
import ru.com.audioguidemobileappbackend.storage.dto.UploadResponse;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/upload")
@RequiredArgsConstructor
@Slf4j
public class UploadController {

    private final StorageService storageService;

    private static final List<String> ALLOWED_IMAGE_TYPES = Arrays.asList(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp"
    );

    private static final long MAX_IMAGE_SIZE = 10 * 1024 * 1024; // 10MB

    /**
     * Загрузить обложку тура
     * POST /upload/tour-cover?tourId=123
     */
    @PostMapping(value = "/tour-cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> uploadTourCover(
            @RequestParam("file") MultipartFile file,
            @RequestParam("tourId") Long tourId,
            @AuthenticationPrincipal User user
    ) {
        log.info("Uploading tour cover for tourId: {} by user: {}", tourId, user.getId());

        validateImageFile(file);
        String url = storageService.uploadTourCover(file, tourId);

        return ResponseEntity.ok(new UploadResponse(url));
    }

    /**
     * Загрузить фото точки
     * POST /upload/point-image?tourId=123&pointId=456
     */
    @PostMapping(value = "/point-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> uploadPointImage(
            @RequestParam("file") MultipartFile file,
            @RequestParam("tourId") Long tourId,
            @RequestParam("pointId") Long pointId,
            @AuthenticationPrincipal User user
    ) {
        log.info("Uploading point image for pointId: {} in tourId: {} by user: {}",
                pointId, tourId, user.getId());

        validateImageFile(file);
        String url = storageService.uploadPointImage(file, tourId, pointId);

        return ResponseEntity.ok(new UploadResponse(url));
    }

    /**
     * Загрузить временное изображение (до создания тура)
     * POST /upload/temp-image
     */
    @PostMapping(value = "/temp-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> uploadTempImage(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User user
    ) {
        log.info("Uploading temp image by user: {}", user.getId());

        validateImageFile(file);
        String url = storageService.uploadTempImage(file, user.getId());

        return ResponseEntity.ok(new UploadResponse(url));
    }

    /**
     * Удалить временные файлы
     * POST /upload/delete-temp
     */
    @PostMapping("/delete-temp")
    public ResponseEntity<Void> deleteTempFiles(
            @RequestBody DeleteTempFilesRequest request,
            @AuthenticationPrincipal User user
    ) {
        log.info("Deleting {} temp files for user {}", request.getUrls().size(), user.getId());

        for (String url : request.getUrls()) {
            try {
                // Проверяем что URL действительно temp файл
                if (url.contains("/temp/uploads/")) {
                    storageService.deleteFile(url);
                } else {
                    log.warn("Attempted to delete non-temp file: {}", url);
                }
            } catch (Exception e) {
                log.error("Error deleting temp file: {}", url, e);
                // Продолжаем удалять остальные
            }
        }

        return ResponseEntity.noContent().build();
    }

    private void validateImageFile(MultipartFile file) {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }

        if (file.getSize() > MAX_IMAGE_SIZE) {
            throw new IllegalArgumentException("File size exceeds maximum allowed size (10MB)");
        }

        String contentType = file.getContentType();
        if (!ALLOWED_IMAGE_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Invalid file type. Allowed: JPEG, PNG, WebP");
        }
    }
}
