package ru.com.audioguidemobileappbackend.translation.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import ru.com.audioguidemobileappbackend.translation.dto.TranslateResponse;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class TranslationService {

    @Value("${yandex.cloud.api-key}")
    private String apiKey;

    @Value("${yandex.cloud.folder-id}")
    private String folderId;

    @Value("${yandex.translate.url}")
    private String translateUrl;

    private final WebClient webClient = WebClient.builder().build();

    /**
     * Переводит текст через Яндекс Translate API v2.
     * Документация: https://cloud.yandex.ru/docs/translate/api-ref/Translation/translate
     */
    public String translate(String text, String sourceLanguage, String targetLanguage) {
        if (text == null || text.isBlank()) {
            return "";
        }

        Map<String, Object> requestBody = Map.of(
                "folderId", folderId,
                "texts", List.of(text),
                "sourceLanguageCode", sourceLanguage,
                "targetLanguageCode", targetLanguage
        );

        TranslateResponse response = webClient.post()
                .uri(translateUrl)
                .header(HttpHeaders.AUTHORIZATION, "Api-Key " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(TranslateResponse.class)
                .block();

        if (response == null
                || response.getTranslations() == null
                || response.getTranslations().isEmpty()) {
            throw new RuntimeException("Empty response from Yandex Translate for language: " + targetLanguage);
        }

        String translated = response.getTranslations().get(0).getText();
        log.debug("Translated [{}→{}]: '{}' → '{}'", sourceLanguage, targetLanguage, text, translated);
        return translated;
    }

}
