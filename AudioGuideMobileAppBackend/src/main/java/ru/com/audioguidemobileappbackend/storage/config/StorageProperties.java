package ru.com.audioguidemobileappbackend.storage.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "storage")
@Data
public class StorageProperties {
    private String provider; // "yandex", "r2", "s3", "minio"
    private YandexConfig yandex = new YandexConfig();
    private R2Config r2 = new R2Config();
    private long presignedUrlExpiration = 3600;

    @Data
    public static class YandexConfig {
        private String accessKey;
        private String secretKey;
        private String bucket;
        private String endpoint;
        private String region;
    }

    @Data
    public static class R2Config {
        private String accountId;
        private String accessKey;
        private String secretKey;
        private String bucket;
        private String publicUrl;
        private String endpoint;
    }
}
