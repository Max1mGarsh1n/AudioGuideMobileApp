package ru.com.audioguidemobileappbackend.scheduling;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.com.audioguidemobileappbackend.storage.service.StorageService;

@Component
@RequiredArgsConstructor
@Slf4j
public class TempFilesCleanupTask {

    private final StorageService storageService;

    /**
     * Удаляет temp файлы старше 24 часов
     * Запускается каждый день в 12:00 AM
     */
    @Scheduled(cron = "0 0 12 * * *")
    public void cleanupOldTempFiles() {
        log.info("Starting cleanup of old temp files");

        try {
            int deletedCount = storageService.cleanupOldTempFiles(24);
            log.info("Cleanup completed. Deleted {} old temp files", deletedCount);
        } catch (Exception e) {
            log.error("Error during temp files cleanup", e);
        }
    }
}
