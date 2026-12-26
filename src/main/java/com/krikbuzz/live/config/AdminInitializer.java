package com.krikbuzz.live.config;

import com.krikbuzz.live.entity.Role;
import com.krikbuzz.live.entity.User;
import com.krikbuzz.live.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

@Component
public class AdminInitializer implements CommandLineRunner {

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.name:Krikbuzz Admin}")
    private String adminName;

    @Value("${app.admin.email:}")
    private String adminEmail;

    @Value("${app.admin.password:}")
    private String adminPassword;

    public AdminInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {

        // Skip if admin initialization is not configured
        if (adminEmail.isBlank() || adminPassword.isBlank()) {

            System.out.println(
                    "Admin initialization skipped: credentials not configured."
            );

            return;
        }

        String email = adminEmail.trim()
                .toLowerCase(Locale.ROOT);

        // Validate password length for BCrypt
        if (adminPassword.length() < 12 ||
                adminPassword.getBytes(StandardCharsets.UTF_8).length > 72) {

            throw new IllegalStateException(
                    "Admin password must contain at least 12 characters "
                            + "and no more than 72 UTF-8 bytes."
            );
        }

        // Check whether the account already exists
        Optional<User> existingUser =
                userRepository.findByEmail(email);

        if (existingUser.isPresent()) {

            if (existingUser.get().getRole() == Role.ADMIN) {

                System.out.println(
                        "Admin account already exists."
                );

                return;
            }

            throw new IllegalStateException(
                    "Admin email belongs to a non-admin account."
            );
        }

        // Create administrator account
        User admin = new User();

        admin.setName(adminName);

        admin.setEmail(email);

        admin.setPassword(
                passwordEncoder.encode(adminPassword)
        );

        admin.setRole(Role.ADMIN);

        userRepository.save(admin);

        System.out.println(
                "Admin account created successfully."
        );
    }
}
