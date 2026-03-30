package ru.com.audioguidemobileappbackend.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.com.audioguidemobileappbackend.auth.jwt.JwtUtil;
import ru.com.audioguidemobileappbackend.auth.dto.AuthResponse;
import ru.com.audioguidemobileappbackend.auth.dto.LoginRequest;
import ru.com.audioguidemobileappbackend.auth.dto.RefreshTokenRequest;
import ru.com.audioguidemobileappbackend.auth.dto.RegisterRequest;
import ru.com.audioguidemobileappbackend.auth.repository.RefreshTokenRepository;
import ru.com.audioguidemobileappbackend.exception.InvalidCredentialsException;
import ru.com.audioguidemobileappbackend.exception.InvalidRefreshTokenException;
import ru.com.audioguidemobileappbackend.exception.UserAlreadyExistsException;
import ru.com.audioguidemobileappbackend.exception.WeakPasswordException;
import ru.com.audioguidemobileappbackend.user.dto.UserDto;
import ru.com.audioguidemobileappbackend.auth.entity.RefreshToken;
import ru.com.audioguidemobileappbackend.user.entity.User;
import ru.com.audioguidemobileappbackend.user.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Сервис аутентификации и авторизации
 *
 * Отвечает за:
 * - Регистрацию пользователей с валидацией
 * - Аутентификацию (login) с обработкой ошибок
 * - Управление refresh tokens
 * - Корректное выбрасывание специфичных исключений
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final String DEFAULT_LANGUAGE = "ru";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuthenticationManager authenticationManager;

    @Value("${jwt.access-token-expiration}")
    private Long accessTokenExpiration;

    @Value("${jwt.refresh-token-expiration}")
    private Long refreshTokenExpiration;

    /**
     * Регистрация нового пользователя
     *
     * @param request данные для регистрации
     * @return AuthResponse с tokens и информацией пользователя
     * @throws UserAlreadyExistsException если email уже зарегистрирован
     * @throws WeakPasswordException если пароль слишком слабый
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        log.info("User registration attempt: email={}", request.getEmail());

        // Валидация email
        validateEmail(request.getEmail());

        // Проверка уникальности
        if (userRepository.existsByEmail(request.getEmail())) {
            log.warn("Registration failed: email {} already exists", request.getEmail());
            throw new UserAlreadyExistsException(request.getEmail());
        }

        // Валидация пароля
        validatePassword(request.getPassword());

        // Создание пользователя
        User user = User.builder()
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .preferredLanguage(request.getPreferredLanguage() != null
                        ? request.getPreferredLanguage()
                        : DEFAULT_LANGUAGE)
                .build();

        user = userRepository.save(user);
        log.info("User registered successfully: userId={}, email={}", user.getId(), user.getEmail());

        // Генерация tokens
        String accessToken = jwtUtil.generateAccessToken(user);
        String refreshToken = createRefreshToken(user);

        return buildAuthResponse(user, accessToken, refreshToken);
    }

    /**
     * Вход в систему
     *
     * @param request данные для входа
     * @return AuthResponse с tokens и информацией пользователя
     * @throws InvalidCredentialsException если email/пароль неверные
     */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        log.info("Login attempt: email={}", request.getEmail());

        // Валидация входных данных
        validateEmail(request.getEmail());
        if (request.getPassword() == null || request.getPassword().isEmpty()) {
            throw new InvalidCredentialsException("Password cannot be empty");
        }

        // Попытка аутентификации
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getEmail(),
                            request.getPassword()
                    )
            );
        } catch (BadCredentialsException e) {
            log.warn("Login failed - bad credentials: email={}", request.getEmail());
            // Преобразуем BadCredentialsException в наш custom exception
            throw new InvalidCredentialsException("Invalid email or password", e);
        } catch (Exception e) {
            log.error("Login failed - unexpected error: email={}", request.getEmail(), e);
            throw new InvalidCredentialsException("Authentication failed", e);
        }

        // Получение пользователя
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> {
                    log.error("User not found after successful authentication: email={}", request.getEmail());
                    return new InvalidCredentialsException("User not found");
                });

        // Удаляем старые refresh tokens (только один active session)
        refreshTokenRepository.deleteByUser(user);

        // Генерация новых tokens
        String accessToken = jwtUtil.generateAccessToken(user);
        String refreshToken = createRefreshToken(user);

        log.info("User logged in successfully: userId={}, email={}", user.getId(), user.getEmail());
        return buildAuthResponse(user, accessToken, refreshToken);
    }

    /**
     * Обновление access token через refresh token
     *
     * @param request с refresh token
     * @return AuthResponse с новыми tokens
     * @throws InvalidRefreshTokenException если token истёк или не найден
     */
    @Transactional
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        log.debug("Processing token refresh request");

        if (request.getRefreshToken() == null || request.getRefreshToken().isEmpty()) {
            throw new InvalidRefreshTokenException("Refresh token is required");
        }

        // Ищем token в БД
        RefreshToken refreshToken = refreshTokenRepository.findByToken(request.getRefreshToken())
                .orElseThrow(() -> {
                    log.warn("Refresh token not found");
                    return new InvalidRefreshTokenException("Refresh token not found");
                });

        // Проверяем expiration
        if (refreshToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            log.info("Refresh token expired: userId={}", refreshToken.getUser().getId());
            refreshTokenRepository.delete(refreshToken);
            throw new InvalidRefreshTokenException("Refresh token has expired");
        }

        User user = refreshToken.getUser();

        // Удаляем старый token
        refreshTokenRepository.delete(refreshToken);

        // Генерируем новые tokens
        String newAccessToken = jwtUtil.generateAccessToken(user);
        String newRefreshToken = createRefreshToken(user);

        log.info("Token refreshed successfully: userId={}", user.getId());
        return buildAuthResponse(user, newAccessToken, newRefreshToken);
    }

    /**
     * Создание новой пары refresh token
     */
    private String createRefreshToken(User user) {
        String token = UUID.randomUUID().toString();

        RefreshToken refreshToken = RefreshToken.builder()
                .token(token)
                .user(user)
                .expiresAt(LocalDateTime.now().plusSeconds(refreshTokenExpiration / 1000))
                .build();

        refreshTokenRepository.save(refreshToken);
        log.debug("Refresh token created for user: userId={}", user.getId());

        return token;
    }

    /**
     * Построение ответа аутентификации
     */
    private AuthResponse buildAuthResponse(User user, String accessToken, String refreshToken) {
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(accessTokenExpiration / 1000)
                .user(UserDto.builder()
                        .id(user.getId())
                        .email(user.getEmail())
                        .preferredLanguage(user.getPreferredLanguage())
                        .build())
                .build();
    }

    /**
     * Валидация email
     */
    private void validateEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            throw new InvalidCredentialsException("Email cannot be empty");
        }

        String trimmedEmail = email.trim();
        if (!trimmedEmail.matches("^[A-Za-z0-9+_.-]+@(.+)$")) {
            throw new InvalidCredentialsException("Invalid email format");
        }
    }

    /**
     * Валидация пароля
     * - Минимум 8 символов
     */
    private void validatePassword(String password) {
        if (password == null || password.isEmpty()) {
            throw new WeakPasswordException("Password cannot be empty");
        }

        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new WeakPasswordException(
                    String.format("Password must be at least %d characters long", MIN_PASSWORD_LENGTH)
            );
        }
    }
}