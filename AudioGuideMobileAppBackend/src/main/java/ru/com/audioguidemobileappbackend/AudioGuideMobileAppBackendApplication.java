package ru.com.audioguidemobileappbackend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AudioGuideMobileAppBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(AudioGuideMobileAppBackendApplication.class, args);
    }

}
