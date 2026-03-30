package ru.com.audioguidemobileappbackend.storage.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class StorageConfig {

    private final StorageProperties storageProperties;

    @Bean
    public S3Client s3Client() {
        log.info("Configuring S3 client for provider: {} with endpoint: {}",
                storageProperties.getProvider(),
                storageProperties.getYandex().getEndpoint());
        String provider = storageProperties.getProvider();

        if ("yandex".equals(provider)) {
            return S3Client.builder()
                    .region(Region.of(storageProperties.getYandex().getRegion()))
                    .endpointOverride(URI.create(storageProperties.getYandex().getEndpoint()))
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(
                                    storageProperties.getYandex().getAccessKey(),
                                    storageProperties.getYandex().getSecretKey()
                            )
                    ))
                    .build();
        } else if ("r2".equals(provider)) {
            return S3Client.builder()
                    .region(Region.of("auto"))
                    .endpointOverride(URI.create(storageProperties.getR2().getEndpoint()))
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(
                                    storageProperties.getR2().getAccessKey(),
                                    storageProperties.getR2().getSecretKey()
                            )
                    ))
                    .build();
        }

        throw new UnsupportedOperationException("Provider not configured: " + provider);
    }

    @Bean
    public S3Presigner s3Presigner() {
        String provider = storageProperties.getProvider();

        if ("yandex".equals(provider)) {
            return S3Presigner.builder()
                    .region(Region.of(storageProperties.getYandex().getRegion()))
                    .endpointOverride(URI.create(storageProperties.getYandex().getEndpoint()))
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(
                                    storageProperties.getYandex().getAccessKey(),
                                    storageProperties.getYandex().getSecretKey()
                            )
                    ))
                    .build();
        } else if ("r2".equals(provider)) {
            return S3Presigner.builder()
                    .region(Region.of("auto"))
                    .endpointOverride(URI.create(storageProperties.getR2().getEndpoint()))
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(
                                    storageProperties.getR2().getAccessKey(),
                                    storageProperties.getR2().getSecretKey()
                            )
                    ))
                    .build();
        }

        throw new UnsupportedOperationException("Provider not configured: " + provider);
    }
}
