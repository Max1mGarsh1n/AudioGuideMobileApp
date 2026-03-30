-- Пользователи
CREATE TABLE users (
                       id BIGSERIAL PRIMARY KEY,
                       email VARCHAR(255) UNIQUE NOT NULL,
                       password_hash VARCHAR(255) NOT NULL,
                       preferred_language VARCHAR(10) DEFAULT 'ru',
                       created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                       updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Refresh токены
CREATE TABLE refresh_tokens (
                                id BIGSERIAL PRIMARY KEY,
                                token VARCHAR(255) UNIQUE NOT NULL,
                                user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                expires_at TIMESTAMP NOT NULL,
                                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Экскурсии
CREATE TABLE tours (
                       id BIGSERIAL PRIMARY KEY,
                       title_ru VARCHAR(255) NOT NULL,
                       description_ru TEXT,
                       city VARCHAR(100),
                       duration_minutes INTEGER,
                       distance_km NUMERIC(5,2),
                       cover_image_url VARCHAR(500),
                       is_active BOOLEAN DEFAULT true,
                       is_public BOOLEAN DEFAULT true,
                       category VARCHAR(50),
                       difficulty_level VARCHAR(20),
                       creator_user_id BIGINT REFERENCES users(id),
                       created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Точки маршрута
CREATE TABLE tour_points (
                             id BIGSERIAL PRIMARY KEY,
                             tour_id BIGINT NOT NULL REFERENCES tours(id) ON DELETE CASCADE,
                             sequence_number INTEGER,
                             latitude NUMERIC(10,8) NOT NULL,
                             longitude NUMERIC(11,8) NOT NULL,
                             trigger_radius_meters INTEGER DEFAULT 50,
                             title_ru VARCHAR(255),
                             description_ru TEXT,
                             image_url VARCHAR(500), -- ссылка на облако
                             created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Переводы (кэш)
CREATE TABLE translations (
                              id BIGSERIAL PRIMARY KEY,
                              entity_type VARCHAR(50) NOT NULL, -- 'tour', 'tour_point'
                              entity_id BIGINT NOT NULL,
                              field_name VARCHAR(50) NOT NULL, -- 'title', 'description'
                              source_language VARCHAR(10) NOT NULL,
                              target_language VARCHAR(10) NOT NULL,
                              translated_text TEXT,
                              translation_status VARCHAR(20) DEFAULT 'pending', -- pending, completed, failed
                              created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                              updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                              UNIQUE(entity_type, entity_id, field_name, target_language)
);

-- Аудиофайлы
CREATE TABLE audio_files (
                             id BIGSERIAL PRIMARY KEY,
                             tour_point_id BIGINT NOT NULL REFERENCES tour_points(id) ON DELETE CASCADE,
                             language VARCHAR(10) NOT NULL,
                             file_url VARCHAR(500) NOT NULL, -- ссылка на облако
                             file_size_bytes BIGINT,
                             duration_seconds INTEGER,
                             status VARCHAR(20) DEFAULT 'pending', -- pending, processing, completed, failed
                             created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                             updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                             UNIQUE(tour_point_id, language)
);

-- Активные экскурсии (для статистики и продолжения)
CREATE TABLE active_tours (
                              id BIGSERIAL PRIMARY KEY,
                              user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                              tour_id BIGINT NOT NULL REFERENCES tours(id) ON DELETE CASCADE,
                              current_point_index INTEGER DEFAULT 0,
                              started_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                              completed_at TIMESTAMP,
                              last_activity_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP -- для автоочистки старых
);

-- Посещённые точки
CREATE TABLE visited_points (
                                id BIGSERIAL PRIMARY KEY,
                                active_tour_id BIGINT NOT NULL REFERENCES active_tours(id) ON DELETE CASCADE,
                                tour_point_id BIGINT NOT NULL REFERENCES tour_points(id) ON DELETE CASCADE,
                                visited_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                                UNIQUE(active_tour_id, tour_point_id)
);

-- Избранные экскурсии
CREATE TABLE favorite_tours (
                                id BIGSERIAL PRIMARY KEY,
                                user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                tour_id BIGINT NOT NULL REFERENCES tours(id) ON DELETE CASCADE,
                                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                                UNIQUE(user_id, tour_id)
);

-- Избранные точки
CREATE TABLE favorite_points (
                                 id BIGSERIAL PRIMARY KEY,
                                 user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                 tour_point_id BIGINT NOT NULL REFERENCES tour_points(id) ON DELETE CASCADE,
                                 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                                 UNIQUE(user_id, tour_point_id)
);

-- Индексы
CREATE INDEX idx_tours_city ON tours(city);
CREATE INDEX idx_tours_category ON tours(category);
CREATE INDEX idx_tours_creator ON tours(creator_user_id);
CREATE INDEX idx_tour_points_tour_id ON tour_points(tour_id);
CREATE INDEX idx_translations_lookup ON translations(entity_type, entity_id, target_language);
CREATE INDEX idx_audio_files_lookup ON audio_files(tour_point_id, language);
CREATE INDEX idx_active_tours_user_active ON active_tours(user_id) WHERE completed_at IS NULL;
CREATE INDEX idx_favorite_tours_user ON favorite_tours(user_id);
CREATE INDEX idx_visited_points_active_tour ON visited_points(active_tour_id);




/* 3. Архитектура для переводов и озвучки

### Как это работает:

**1. Фотографии и аудио:**
- Храним **только ссылки** в БД (`image_url`, `file_url`)
- Сами файлы в **S3/Yandex Object Storage/MinIO**
- При загрузке возвращаем **presigned URL** (временная ссылка на час)

**2. Статусы обработки:**
```
translations.translation_status:
- pending    → перевод запрошен, в очереди
- completed  → перевод готов
- failed     → ошибка перевода

audio_files.status:
- pending    → озвучка запрошена, в очереди
- processing → генерируется аудио
- completed  → аудио готово
- failed     → ошибка генерации
```

**3. Логика работы:**
```
Пользователь запрашивает тур на английском:
1. Проверяем translations для tour и всех точек
2. Если translation.status = 'completed' → возвращаем
3. Если translation.status = 'pending' → возвращаем русский + флаг "перевод в процессе"
4. Если перевода нет → создаём запись со статусом 'pending' + отправляем в очередь

Пользователь скачивает тур:
1. Проверяем audio_files для всех точек на нужном языке
2. Если audio.status = 'completed' → возвращаем URL
3. Если audio.status = 'pending/processing' → возвращаем статус
4. Если аудио нет → создаём запись + отправляем в очередь*/