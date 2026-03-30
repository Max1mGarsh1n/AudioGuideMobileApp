package ru.com.audioguidemobileappbackend.auth.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import ru.com.audioguidemobileappbackend.auth.jwt.JwtAuthenticationFilter;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Конфигурация безопасности Spring
 *
 * Отвечает за:
 * - JWT аутентификацию
 * - CORS конфигурацию (с поддержкой переменных окружения)
 * - Авторизацию endpoints
 * - Управление сессиями (stateless)
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
@Slf4j
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final UserDetailsService userDetailsService;

    /**
     * CORS allowed origins из конфигурации
     * Формат: "http://localhost:19000,http://192.168.1.1,https://yourdomain.com"
     */
    @Value("${cors.allowed-origins:http://localhost:19000,http://localhost:8081}")
    private String allowedOrigins;

    @Value("${cors.allowed-methods:GET,POST,PUT,DELETE,OPTIONS}")
    private String allowedMethods;

    @Value("${cors.allowed-headers:Content-Type,Authorization}")
    private String allowedHeaders;

    @Value("${cors.max-age:3600}")
    private Long maxAge;

    /**
     * Main security filter chain
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // CORS конфигурация
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                // CSRF отключен (используется JWT, а не cookies)
                .csrf(csrf -> csrf.disable())

                // Авторизация endpoints
                .authorizeHttpRequests(auth -> auth
                        // Публичные endpoints
                        .requestMatchers("/auth/**").permitAll()
                        .requestMatchers("/tours/*/description").permitAll()
                        .requestMatchers("/tours/search").permitAll()
                        // Остальное требует аутентификации
                        .anyRequest().authenticated()
                )

                // Stateless сессии (JWT не требует сессий)
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )

                // Аутентификация провайдер
                .authenticationProvider(authenticationProvider())

                // Добавляем JWT фильтр перед стандартным
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * CORS конфигурация из переменных окружения
     * Поддерживает:
     * - Wildcard: http://192.168.*.*
     * - Exact match: http://localhost:19000
     * - Domain: https://yourdomain.com
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        // Парсим origins из конфигурации
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(o -> !o.isEmpty())
                .collect(Collectors.toList());

        log.info("CORS configured for origins: {}", origins);

        // Если есть wildcard, разрешаем все
        if (origins.contains("*")) {
            configuration.setAllowCredentials(false);
            configuration.addAllowedOriginPattern("*");
        } else {
            configuration.setAllowCredentials(true);
            origins.forEach(origin -> {
                if (origin.contains("*")) {
                    // Spring understands wildcard origin patterns here as-is.
                    configuration.addAllowedOriginPattern(origin);
                } else {
                    configuration.addAllowedOrigin(origin);
                }
            });
        }

        // Методы
        Arrays.stream(allowedMethods.split(","))
                .map(String::trim)
                .forEach(configuration::addAllowedMethod);

        // Headers
        Arrays.stream(allowedHeaders.split(","))
                .map(String::trim)
                .forEach(configuration::addAllowedHeader);

        // Exposed headers для клиента
        configuration.addExposedHeader("Authorization");
        configuration.addExposedHeader("Content-Disposition");

        // Max age
        configuration.setMaxAge(maxAge);

        // Регистрируем конфигурацию
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);

        return source;
    }

    /**
     * Authentication provider с BCrypt кодированием
     */
    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    /**
     * Authentication manager для использования в AuthService
     */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config)
            throws Exception {
        return config.getAuthenticationManager();
    }

    /**
     * Password encoder - BCrypt для безопасного хранения паролей
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
