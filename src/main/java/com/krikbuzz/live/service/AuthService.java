package com.krikbuzz.live.service;

import com.krikbuzz.live.dto.AuthResponse;
import com.krikbuzz.live.dto.LoginRequest;
import com.krikbuzz.live.dto.SignupRequest;

import com.krikbuzz.live.entity.Role;
import com.krikbuzz.live.entity.User;

import com.krikbuzz.live.repository.UserRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    // =========================================
    // USER REGISTRATION
    // =========================================

    public AuthResponse signup(SignupRequest request) {

        String email = request.getEmail()
                .trim()
                .toLowerCase(Locale.ROOT);

        String name = request.getName().trim();

        String password = request.getPassword();

        if (userRepository.existsByEmail(email)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Email is already registered"
            );
        }

        validatePasswordLength(password);

        User user = new User();

        user.setName(name);

        user.setEmail(email);

        // Store hashed password instead of plain text
        user.setPassword(
                passwordEncoder.encode(password)
        );

        // Every new registered user becomes a FAN
        user.setRole(Role.FAN);

        User savedUser;

        try {

            savedUser = userRepository.saveAndFlush(user);

        } catch (DataIntegrityViolationException ex) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Unable to register user"
            );
        }

        String token = jwtService.generateToken(savedUser);

        return new AuthResponse(token, savedUser);
    }

    // =========================================
    // USER LOGIN
    // =========================================

    public AuthResponse login(LoginRequest request) {

        String email = request.getEmail()
                .trim()
                .toLowerCase(Locale.ROOT);

        String password = request.getPassword();

        validatePasswordLength(password);

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Invalid email or password"
                        )
                );

        if (!passwordEncoder.matches(
                password,
                user.getPassword())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password"
            );
        }

        String token = jwtService.generateToken(user);

        return new AuthResponse(token, user);
    }

    // =========================================
    // GET CURRENT USER
    // =========================================

    public AuthResponse.UserInfo getCurrentUser(String email) {

        User user = userRepository.findByEmail(
                        email.trim().toLowerCase(Locale.ROOT)
                )
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "User not found"
                        )
                );

        return new AuthResponse.UserInfo(user);
    }

    // =========================================
    // BCRYPT PASSWORD LENGTH VALIDATION
    // =========================================

    private void validatePasswordLength(String password) {

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password must not exceed 72 bytes"
            );
        }
    }
}
