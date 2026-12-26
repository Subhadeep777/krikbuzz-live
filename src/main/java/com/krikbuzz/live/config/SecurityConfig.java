package com.krikbuzz.live.config;

import com.krikbuzz.live.security.JwtAuthenticationFilter;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.HttpMethod;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter) {

        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    // ==========================================
    // PASSWORD HASHING
    // ==========================================

    @Bean
    public PasswordEncoder passwordEncoder() {

        return new BCryptPasswordEncoder();
    }

    // ==========================================
    // PREVENT DUPLICATE FILTER REGISTRATION
    // ==========================================

    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter>
    jwtFilterRegistration() {

        FilterRegistrationBean<JwtAuthenticationFilter>
                registration = new FilterRegistrationBean<>();

        registration.setFilter(jwtAuthenticationFilter);
        registration.setEnabled(false);

        return registration;
    }

    // ==========================================
    // SECURITY FILTER CHAIN
    // ==========================================

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http) throws Exception {

        http

                // JWT-based authentication

                .csrf(AbstractHttpConfigurer::disable)

                .formLogin(AbstractHttpConfigurer::disable)

                .httpBasic(AbstractHttpConfigurer::disable)

                // No server-side login sessions

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                // ==========================================
                // API ACCESS PERMISSIONS
                // ==========================================

                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/matches/*/simulate"
                        ).hasRole("ADMIN")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/health"
                        ).permitAll()

                        // Public frontend files

                        .requestMatchers(
                                "/",
                                "/index.html",
                                "/manifest.webmanifest",
                                "/sw.js",
                                "/offline-scorecard.html",
                                "/login.html",
                                "/admin.html",
                                "/websocket-test.html",
                                "/css/**",
                                "/js/**",
                                "/images/**",
                                "/favicon.ico",
                                "/error"
                        ).permitAll()

                        // Public authentication endpoints

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/auth/signup",
                                "/api/auth/login"
                        ).permitAll()

                        // Current user information

                        .requestMatchers(
                                "/api/auth/me"
                        ).authenticated()

                        // Public WebSocket handshake

                        .requestMatchers(
                                "/ws",
                                "/ws/**"
                        ).permitAll()

                        // Admin-only endpoints

                        .requestMatchers(
                                "/api/admin/**"
                        ).hasRole("ADMIN")

                        // ==========================================
                        // PUBLIC ASK THE MATCH
                        // ==========================================

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/matches/*/ask"
                        ).permitAll()

                        // ==========================================
                        // FAN PREDICTION SYSTEM
                        // ==========================================

                        // Submit prediction

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/matches/*/predictions"
                        ).hasAnyRole("FAN", "ADMIN")

                        // View personal prediction history

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/matches/*/predictions/me"
                        ).hasAnyRole("FAN", "ADMIN")

                        // Public match leaderboard

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/matches/*/leaderboard"
                        ).permitAll()

                        // Deny unspecified match prediction endpoints

                        .requestMatchers(
                                "/api/matches/*/predictions",
                                "/api/matches/*/predictions/**"
                        ).denyAll()

                        // ==========================================
                        // REAL-TIME FAN CHAT SYSTEM
                        // ==========================================

                        // Anyone can view chat history

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/matches/*/chat"
                        ).permitAll()

                        // Only authenticated fans and admins
                        // can send chat messages

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/matches/*/chat"
                        ).hasAnyRole("FAN", "ADMIN")

                        // Deny unspecified chat endpoints

                        .requestMatchers(
                                "/api/matches/*/chat",
                                "/api/matches/*/chat/**"
                        ).denyAll()

                        // ==========================================
                        // PUBLIC CRICKET DATA
                        // ==========================================

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/teams/**",
                                "/api/players/**",
                                "/api/matches/**",
                                "/api/innings/**",
                                "/api/balls/**",
                                "/api/scorecards/**",
                                "/api/live-score/**",
                                "/api/live-scores/**",
                                "/api/leaderboard/**",
                                "/api/predictions/leaderboard/**",
                                "/api/chat/**"
                        ).permitAll()

                        // ==========================================
                        // ADMIN-ONLY CRICKET MODIFICATIONS
                        // ==========================================

                        .requestMatchers(
                                "/api/teams/**",
                                "/api/players/**",
                                "/api/matches/**",
                                "/api/innings/**",
                                "/api/balls/**"
                        ).hasRole("ADMIN")

                        // ==========================================
                        // FAN ENGAGEMENT FEATURES
                        // ==========================================

                        .requestMatchers(
                                "/api/predictions/**",
                                "/api/chat/**",
                                "/api/ai/**"
                        ).hasAnyRole("FAN", "ADMIN")

                        // Deny unspecified endpoints

                        .anyRequest().denyAll()
                )

                // ==========================================
                // SECURITY ERROR RESPONSES
                // ==========================================

                .exceptionHandling(exception -> exception

                        // 401 Unauthorized

                        .authenticationEntryPoint(
                                (request, response, ex) -> {

                                    response.setStatus(401);

                                    response.setContentType(
                                            "application/json"
                                    );

                                    response.getWriter().write(
                                            "{\"message\":\"Authentication required\"}"
                                    );
                                }
                        )

                        // 403 Forbidden

                        .accessDeniedHandler(
                                (request, response, ex) -> {

                                    response.setStatus(403);

                                    response.setContentType(
                                            "application/json"
                                    );

                                    response.getWriter().write(
                                            "{\"message\":\"Access denied\"}"
                                    );
                                }
                        )
                )

                // ==========================================
                // JWT AUTHENTICATION FILTER
                // ==========================================

                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }
}