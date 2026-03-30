package ru.com.audioguidemobileappbackend.tts.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import ru.com.audioguidemobileappbackend.audio.SupportedLanguages;
import ru.com.audioguidemobileappbackend.storage.service.StorageService;
import ru.com.audioguidemobileappbackend.tts.dto.AudioResult;

@Service
@RequiredArgsConstructor
@Slf4j
public class TtsService {

    @Value("${yandex.cloud.api-key}")
    private String apiKey;

    @Value("${yandex.cloud.folder-id}")
    private String folderId;

    @Value("${yandex.speechkit.url}")
    private String speechKitUrl;

    private final StorageService storageService;
    private final WebClient webClient = WebClient.builder().build();

    private static final String DEFAULT_VOICE = "alena";
    private static final String DEFAULT_LANG  = "ru-RU";

    public AudioResult synthesizeAndUpload(String text, String language, Long tourPointId) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Text for synthesis is empty");
        }
        if (!SupportedLanguages.isSupported(language)) {
            throw new IllegalArgumentException("TTS not supported for language: " + language);
        }

        String voice = SupportedLanguages.VOICE_MAP.getOrDefault(language, DEFAULT_VOICE);
        String lang  = SupportedLanguages.LANG_CODE_MAP.getOrDefault(language, DEFAULT_LANG);

        log.info("Synthesizing: pointId={}, lang={}, voice={}, chars={}",
                tourPointId, lang, voice, text.length());

        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("folderId", folderId);  // обязательно для SpeechKit v1
        formData.add("text", text);
        formData.add("lang", lang);          // ru-RU, en-US, de-DE...
        formData.add("voice", voice);
        formData.add("format", "mp3");
        formData.add("speed", "1.0");

        byte[] audioBytes = webClient.post()
                .uri(speechKitUrl)
                .header("Authorization", "Api-Key " + apiKey)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(formData))
                .retrieve()
                .onStatus(
                        status -> status.is4xxClientError() || status.is5xxServerError(),
                        response -> response.bodyToMono(String.class).map(body -> {
                            log.error("SpeechKit error {}: {}", response.statusCode(), body);
                            return new RuntimeException("SpeechKit error: " + body);
                        })
                )
                .bodyToMono(byte[].class)
                .block();

        if (audioBytes == null || audioBytes.length == 0) {
            throw new RuntimeException("Empty audio response from SpeechKit");
        }

        String fileUrl = storageService.uploadAudioFile(audioBytes, tourPointId, language);

        int wordCount = text.split("\\s+").length;
        int wpm = "ru".equals(language) ? 150 : 130;
        int estimatedDuration = Math.max(1, (wordCount * 60) / wpm);

        log.info("Audio ready: pointId={}, lang={}, size={}b, ~{}s",
                tourPointId, language, audioBytes.length, estimatedDuration);

        return AudioResult.builder()
                .fileUrl(fileUrl)
                .fileSizeBytes((long) audioBytes.length)
                .durationSeconds(estimatedDuration)
                .build();
    }

}
