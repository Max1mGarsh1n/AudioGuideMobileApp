package ru.com.audioguidemobileappbackend.auth.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.SignatureException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Утилита для работы с JWT (JSON Web Tokens)
 *
 * Включает:
 * - Генерацию access tokens для пользователей
 * - Валидацию и парсинг токенов
 * - Извлечение информации (username, claims)
 * - Обработку всех типов JWT ошибок
 * - Логирование для security событий
 */
@Component
@Slf4j
public class JwtUtil {

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.access-token-expiration}")
    private Long accessTokenExpiration;

    /**
     * Получить signing key из secret string
     * Используется для подписания и валидации JWT
     */
    private Key getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes());
    }

    /**
     * Извлечь username (subject) из токена
     * @param token JWT token
     * @return email пользователя
     * @throws JwtException если токен невалиден
     */
    public String extractUsername(String token) {
        try {
            String username = extractClaim(token, Claims::getSubject);
            log.debug("Successfully extracted username from token");
            return username;
        } catch (ExpiredJwtException e) {
            log.warn("Cannot extract username: token has expired");
            throw e;
        } catch (JwtException e) {
            log.warn("Cannot extract username: invalid token");
            throw e;
        }
    }

    /**
     * Извлечь дату истечения из токена
     * @param token JWT token
     * @return дата истечения
     */
    public Date extractExpiration(String token) {
        try {
            return extractClaim(token, Claims::getExpiration);
        } catch (JwtException e) {
            log.warn("Cannot extract expiration: {}", e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * Извлечь произвольный claim из токена
     * @param token JWT token
     * @param claimsResolver функция для получения значения из claims
     * @return значение claim'а
     */
    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        try {
            final Claims claims = extractAllClaims(token);
            return claimsResolver.apply(claims);
        } catch (JwtException e) {
            throw e;
        }
    }

    /**
     * Извлечь все claims из токена
     * Это основной метод парсинга токена с обработкой ошибок
     *
     * @param token JWT token для парсинга
     * @return Claims объект с данными
     *
     * @throws ExpiredJwtException токен истёк
     * @throws SignatureException токен поддельный (неверная подпись)
     * @throws MalformedJwtException токен повреждён
     * @throws UnsupportedJwtException неподдерживаемый тип токена
     * @throws IllegalArgumentException null или пустой токен
     */
    private Claims extractAllClaims(String token) {
        try {
            return Jwts.parserBuilder()
                    .setSigningKey(getSigningKey())
                    .build()
                    .parseClaimsJws(token)
                    .getBody();

        } catch (ExpiredJwtException e) {
            // Токен истёк - нужен refresh
            log.warn("JWT token has expired");
            throw e;

        } catch (SignatureException e) {
            // Невалидная подпись - токен поддельный или изменён
            log.warn("JWT signature validation failed - possible token tampering");
            throw e;

        } catch (MalformedJwtException e) {
            // Токен повреждён, неверный формат
            log.warn("Malformed JWT token - invalid format");
            throw e;

        } catch (UnsupportedJwtException e) {
            // Неподдерживаемый алгоритм или тип токена
            log.warn("Unsupported JWT token type");
            throw e;

        } catch (IllegalArgumentException e) {
            // Null, пустой токен или другие ошибки парсинга
            log.warn("Invalid JWT token argument: {}", e.getMessage());
            throw e;

        } catch (JwtException e) {
            // Общая ошибка JWT (на случай если будут другие типы)
            log.error("Unexpected JWT error: {}", e.getMessage());
            throw e;
        }
    }

    /**
     * Проверить, истёк ли токен
     * @param token JWT token
     * @return true если истёк, false если ещё валиден
     */
    private Boolean isTokenExpired(String token) {
        try {
            Date expiration = extractExpiration(token);
            boolean expired = expiration.before(new Date());
            if (expired) {
                log.debug("Token has expired");
            }
            return expired;
        } catch (ExpiredJwtException e) {
            log.debug("Token is expired");
            return true;
        } catch (JwtException e) {
            // Если ошибка при парсинге - считаем токен истёкшим
            log.debug("Error checking token expiration: {}", e.getClass().getSimpleName());
            return true;
        }
    }

    /**
     * Сгенерировать access token для пользователя
     * @param userDetails информация о пользователе
     * @return JWT access token
     */
    public String generateAccessToken(UserDetails userDetails) {
        try {
            Map<String, Object> claims = new HashMap<>();
            String token = createToken(claims, userDetails.getUsername(), accessTokenExpiration);
            log.info("Access token generated for user: {}", userDetails.getUsername());
            return token;
        } catch (Exception e) {
            log.error("Failed to generate access token: {}", e.getMessage());
            throw new RuntimeException("Failed to generate token", e);
        }
    }

    /**
     * Создать JWT токен с параметрами
     * @param claims данные для включения в токен
     * @param subject subject (username/email)
     * @param expiration время жизни в миллисекундах
     * @return готовый JWT токен
     */
    private String createToken(Map<String, Object> claims, String subject, Long expiration) {
        try {
            Date now = new Date(System.currentTimeMillis());
            Date expiryDate = new Date(System.currentTimeMillis() + expiration);

            return Jwts.builder()
                    .setClaims(claims)
                    .setSubject(subject)
                    .setIssuedAt(now)
                    .setExpiration(expiryDate)
                    .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                    .compact();

        } catch (Exception e) {
            log.error("Error creating JWT token: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to create JWT token", e);
        }
    }

    /**
     * Валидировать token учитывая userDetails
     * Проверяет:
     * 1. Username совпадает
     * 2. Токен не истёк
     *
     * @param token JWT token для валидации
     * @param userDetails информация о пользователе для проверки
     * @return true если валиден, false иначе
     */
    public Boolean validateToken(String token, UserDetails userDetails) {
        try {
            final String username = extractUsername(token);

            if (!username.equals(userDetails.getUsername())) {
                log.debug("Token username does not match user: token={}, user={}",
                        username, userDetails.getUsername());
                return false;
            }

            if (isTokenExpired(token)) {
                log.debug("Token is expired for user: {}", username);
                return false;
            }

            log.debug("Token validated successfully for user: {}", username);
            return true;

        } catch (ExpiredJwtException e) {
            log.debug("Cannot validate expired token");
            return false;
        } catch (JwtException e) {
            log.debug("Token validation failed: {}", e.getClass().getSimpleName());
            return false;
        } catch (Exception e) {
            log.warn("Unexpected error during token validation: {}", e.getMessage());
            return false;
        }
    }

}