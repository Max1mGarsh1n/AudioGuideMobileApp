package ru.com.audioguidemobileappbackend.storage.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.com.audioguidemobileappbackend.exception.StorageException;
import ru.com.audioguidemobileappbackend.storage.config.StorageProperties;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.ObjectCannedACL;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class StorageService {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final StorageProperties storageProperties;

    /**
     * Переместить обложку тура из temp в постоянное хранилище
     */
    public String moveTourCoverFromTemp(String tempUrl, Long tourId) {
        try {
            String tempKey = extractKeyFromUrl(tempUrl);
            String newKey = String.format("photos/tours/%d/cover.jpg", tourId);
            return moveFile(tempKey, newKey);
        } catch (Exception e) {
            log.error("Error moving tour cover from temp", e);
            throw new StorageException("Failed to move tour cover: " + e.getMessage());
        }
    }

    /**
     * Переместить фото точки из temp в постоянное хранилище
     */
    public String movePointImageFromTemp(String tempUrl, Long tourId, Long pointId) {
        try {
            String tempKey = extractKeyFromUrl(tempUrl);
            String extension = getFileExtension(tempKey);
            String newKey = String.format("photos/points/%d/%d%s", tourId, pointId, extension);
            return moveFile(tempKey, newKey);
        } catch (Exception e) {
            log.error("Error moving point image from temp", e);
            throw new StorageException("Failed to move point image: " + e.getMessage());
        }
    }

    /**
     * Переместить файл в S3
     */
    private String moveFile(String sourceKey, String destinationKey) {
        try {
            String bucketName = getBucketName();

            log.info("Moving file from {} to {}", sourceKey, destinationKey);

            CopyObjectRequest copyRequest = CopyObjectRequest.builder()
                    .sourceBucket(bucketName)
                    .sourceKey(sourceKey)
                    .destinationBucket(bucketName)
                    .destinationKey(destinationKey)
                    .acl(ObjectCannedACL.PUBLIC_READ)
                    .build();

            s3Client.copyObject(copyRequest);

            DeleteObjectRequest deleteRequest = DeleteObjectRequest.builder()
                    .bucket(bucketName)
                    .key(sourceKey)
                    .build();

            s3Client.deleteObject(deleteRequest);

            String newUrl = getPublicUrl(destinationKey);
            log.info("File moved successfully to: {}", newUrl);

            return newUrl;

        } catch (Exception e) {
            log.error("Error moving file from {} to {}", sourceKey, destinationKey, e);
            throw new StorageException("Failed to move file: " + e.getMessage());
        }
    }

    // ==================== ФОТОГРАФИИ ТУРОВ ====================

    public String uploadTourCover(MultipartFile file, Long tourId) {
        String key = String.format("photos/tours/%d/cover.jpg", tourId);
        return uploadImage(file, key);
    }

    public String uploadPointImage(MultipartFile file, Long tourId, Long pointId) {
        String extension = getFileExtension(file.getOriginalFilename());
        String key = String.format("photos/points/%d/%d%s", tourId, pointId, extension);
        return uploadImage(file, key);
    }

    public String uploadTempImage(MultipartFile file, Long userId) {
        String extension = getFileExtension(file.getOriginalFilename());
        String timestamp = System.currentTimeMillis() + "";
        String uuid = UUID.randomUUID().toString();
        String key = String.format("temp/uploads/%d/%s_%s%s", userId, uuid, timestamp, extension);
        return uploadImage(file, key);
    }

    // ==================== АУДИО ====================

    /**
     * Загрузить аудиофайл по tourId + pointId (используется при прямой загрузке)
     * Путь: audio/{tourId}/{pointId}/{language}.mp3
     */
    public String uploadAudio(byte[] audioData, Long tourId, Long pointId, String language) {
        String key = String.format("audio/%d/%d/%s.mp3", tourId, pointId, language);
        return uploadFile(audioData, key, "audio/mpeg");
    }

    /**
     * Загрузить аудиофайл сгенерированный TTS-воркером (только по pointId).
     * Путь: audio/points/{tourPointId}/{language}.mp3
     *
     * Используется TtsService — он не знает tourId, только tourPointId.
     */
    public String uploadAudioFile(byte[] audioData, Long tourPointId, String language) {
        String key = String.format("audio/points/%d/%s.mp3", tourPointId, language);
        return uploadFile(audioData, key, "audio/mpeg");
    }

    // ==================== УДАЛЕНИЕ ====================

    public void deleteTourFiles(Long tourId) {
        try {
            deleteFilesByPrefix(String.format("photos/tours/%d/", tourId));
            deleteFilesByPrefix(String.format("photos/points/%d/", tourId));
            deleteFilesByPrefix(String.format("audio/%d/", tourId));
            log.info("Deleted all files for tour {}", tourId);
        } catch (Exception e) {
            log.error("Error deleting tour files for tourId: {}", tourId, e);
        }
    }

    public void deletePointFiles(Long tourId, Long pointId) {
        try {
            deleteFilesByPrefix(String.format("photos/points/%d/%d", tourId, pointId));
            deleteFilesByPrefix(String.format("audio/%d/%d/", tourId, pointId));
            log.info("Deleted all files for point {} in tour {}", pointId, tourId);
        } catch (Exception e) {
            log.error("Error deleting point files for pointId: {} in tourId: {}", pointId, tourId, e);
        }
    }

    public void deleteTempFiles(Long userId) {
        deleteFilesByPrefix(String.format("temp/uploads/%d/", userId));
    }

    public int cleanupOldTempFiles(int olderThanHours) {
        try {
            String bucketName = getBucketName();
            String prefix = "temp/uploads/";

            log.info("Cleaning up temp files older than {} hours", olderThanHours);

            ListObjectsV2Request listRequest = ListObjectsV2Request.builder()
                    .bucket(bucketName)
                    .prefix(prefix)
                    .build();

            ListObjectsV2Response listResponse = s3Client.listObjectsV2(listRequest);

            Instant cutoffTime = Instant.now().minus(Duration.ofHours(olderThanHours));
            int deletedCount = 0;

            for (S3Object s3Object : listResponse.contents()) {
                if (s3Object.lastModified().isBefore(cutoffTime)) {
                    DeleteObjectRequest deleteRequest = DeleteObjectRequest.builder()
                            .bucket(bucketName)
                            .key(s3Object.key())
                            .build();
                    s3Client.deleteObject(deleteRequest);
                    deletedCount++;
                    log.debug("Deleted old temp file: {}", s3Object.key());
                }
            }

            return deletedCount;

        } catch (Exception e) {
            log.error("Error cleaning up old temp files", e);
            throw new StorageException("Failed to cleanup old temp files: " + e.getMessage());
        }
    }

    // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================

    private String uploadImage(MultipartFile file, String key) {
        try {
            log.info("Uploading image to: {}", key);

            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(getBucketName())
                    .key(key)
                    .contentType(file.getContentType())
                    .acl(ObjectCannedACL.PUBLIC_READ)
                    .build();

            s3Client.putObject(putObjectRequest, RequestBody.fromBytes(file.getBytes()));

            String publicUrl = getPublicUrl(key);
            log.info("Image uploaded successfully: {}", publicUrl);

            return publicUrl;

        } catch (IOException e) {
            log.error("Error uploading image", e);
            throw new StorageException("Failed to upload image: " + e.getMessage());
        }
    }

    private String uploadFile(byte[] data, String key, String contentType) {
        try {
            log.info("Uploading file to: {}", key);

            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(getBucketName())
                    .key(key)
                    .contentType(contentType)
                    .acl(ObjectCannedACL.PUBLIC_READ)
                    .build();

            s3Client.putObject(putObjectRequest, RequestBody.fromBytes(data));

            String publicUrl = getPublicUrl(key);
            log.info("File uploaded successfully: {}", publicUrl);

            return publicUrl;

        } catch (Exception e) {
            log.error("Error uploading file", e);
            throw new StorageException("Failed to upload file: " + e.getMessage());
        }
    }

    private void deleteFilesByPrefix(String prefix) {
        try {
            String bucketName = getBucketName();

            ListObjectsV2Request listRequest = ListObjectsV2Request.builder()
                    .bucket(bucketName)
                    .prefix(prefix)
                    .build();

            ListObjectsV2Response listResponse = s3Client.listObjectsV2(listRequest);

            for (S3Object s3Object : listResponse.contents()) {
                DeleteObjectRequest deleteRequest = DeleteObjectRequest.builder()
                        .bucket(bucketName)
                        .key(s3Object.key())
                        .build();
                s3Client.deleteObject(deleteRequest);
                log.debug("Deleted file: {}", s3Object.key());
            }

            log.info("Deleted {} files with prefix: {}", listResponse.contents().size(), prefix);

        } catch (Exception e) {
            log.error("Error deleting files with prefix: {}", prefix, e);
            throw new StorageException("Failed to delete files: " + e.getMessage());
        }
    }

    public void deleteFile(String url) {
        try {
            String key = extractKeyFromUrl(url);
            String bucketName = getBucketName();

            log.info("Deleting file: {}", key);

            DeleteObjectRequest deleteObjectRequest = DeleteObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();

            s3Client.deleteObject(deleteObjectRequest);
            log.info("File deleted successfully: {}", key);

        } catch (Exception e) {
            log.error("Error deleting file: {}", url, e);
        }
    }

    public boolean fileExists(String url) {
        try {
            String key = extractKeyFromUrl(url);

            HeadObjectRequest headObjectRequest = HeadObjectRequest.builder()
                    .bucket(getBucketName())
                    .key(key)
                    .build();

            s3Client.headObject(headObjectRequest);
            return true;

        } catch (NoSuchKeyException e) {
            return false;
        } catch (Exception e) {
            log.error("Error checking file existence: {}", url, e);
            return false;
        }
    }

    public String getPresignedUrl(String key) {
        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(getBucketName())
                    .key(key)
                    .build();

            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofSeconds(storageProperties.getPresignedUrlExpiration()))
                    .getObjectRequest(getObjectRequest)
                    .build();

            PresignedGetObjectRequest presignedRequest = s3Presigner.presignGetObject(presignRequest);

            return presignedRequest.url().toString();

        } catch (Exception e) {
            log.error("Error generating presigned URL for key: {}", key, e);
            throw new StorageException("Failed to generate presigned URL");
        }
    }

    private String getBucketName() {
        String provider = storageProperties.getProvider();
        if ("yandex".equals(provider)) {
            return storageProperties.getYandex().getBucket();
        } else if ("r2".equals(provider)) {
            return storageProperties.getR2().getBucket();
        }
        throw new UnsupportedOperationException("Provider not configured: " + provider);
    }

    private String getPublicUrl(String key) {
        String provider = storageProperties.getProvider();
        if ("yandex".equals(provider)) {
            return String.format("https://storage.yandexcloud.net/%s/%s",
                    storageProperties.getYandex().getBucket(), key);
        } else if ("r2".equals(provider)) {
            return storageProperties.getR2().getPublicUrl() + "/" + key;
        }
        throw new UnsupportedOperationException("Provider not configured: " + provider);
    }

    private String extractKeyFromUrl(String url) {
        String provider = storageProperties.getProvider();
        if ("yandex".equals(provider)) {
            String bucketUrl = "https://storage.yandexcloud.net/"
                    + storageProperties.getYandex().getBucket() + "/";
            if (url.startsWith(bucketUrl)) {
                return url.substring(bucketUrl.length());
            }
        } else if ("r2".equals(provider)) {
            String publicUrl = storageProperties.getR2().getPublicUrl();
            if (url.startsWith(publicUrl)) {
                return url.substring(publicUrl.length() + 1);
            }
        }
        return url;
    }

    private String getFileExtension(String filename) {
        if (filename == null || filename.isEmpty()) {
            return ".jpg";
        }
        int dotIndex = filename.lastIndexOf('.');
        return dotIndex > 0 ? filename.substring(dotIndex) : ".jpg";
    }
}