package ru.com.audioguidemobileappbackend.audio;

import java.util.Map;
import java.util.Set;

/**
 * Поддерживаемые языки для перевода и озвучки.
 * Хранить в БД нет смысла — данные статичны и привязаны к возможностям Yandex SpeechKit.
 * При добавлении нового языка — добавить сюда + добавить голос в TtsService.
 */
public final class SupportedLanguages {

    private SupportedLanguages() {}

    public static final String RUSSIAN = "ru";

    public static final Set<String> ALL = Set.of("ru", "en", "de", "kk", "uz");

    /** Голоса SpeechKit по коду языка */
    public static final Map<String, String> VOICE_MAP = Map.of(
            "ru", "alena",
            "en", "john",
            "de", "lea",
            "kk", "amira",
            "uz", "nigora"
    );

    /** Коды языков для SpeechKit API */
    public static final Map<String, String> LANG_CODE_MAP = Map.of(
            "ru", "ru-RU",
            "en", "en-US",
            "de", "de-DE",
            "kk", "kk-KK",
            "uz", "uz-UZ"
    );

    public static boolean isSupported(String language) {
        return ALL.contains(language);
    }
}
