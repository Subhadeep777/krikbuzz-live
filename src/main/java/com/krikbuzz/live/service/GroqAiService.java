package com.krikbuzz.live.service;

import jakarta.annotation.PostConstruct;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Semaphore;

@Service
public class GroqAiService {

    private static final Logger log =
            LoggerFactory.getLogger(GroqAiService.class);

    private static final URI API_URL = URI.create(
            "https://api.groq.com/openai/v1/chat/completions"
    );

    public enum Feature {
        COMMENTARY, ASSISTANT, MODERATION
    }

    private final JsonMapper json;
    private final String apiKey;
    private final String model;
    private final boolean enabled;
    private final int dailyLimit;
    private final int commentaryDailyLimit;
    private final int minuteLimit;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private final Semaphore concurrentCalls = new Semaphore(2);

    private final ArrayDeque<Long> recentCalls =
            new ArrayDeque<>();

    private LocalDate quotaDay =
            LocalDate.now(ZoneOffset.UTC);

    private int dailyCalls;
    private int commentaryCalls;

    private volatile long retryAfterMillis;

    public GroqAiService(
            JsonMapper json,

            @Value("${app.ai.api-key:}")
            String apiKey,

            @Value("${app.ai.model:openai/gpt-oss-20b}")
            String model,

            @Value("${app.ai.enabled:false}")
            boolean enabled,

            @Value("${app.ai.daily-limit:90}")
            int dailyLimit,

            @Value("${app.ai.commentary-daily-limit:55}")
            int commentaryDailyLimit,

            @Value("${app.ai.minute-limit:8}")
            int minuteLimit) {

        this.json = json;
        this.apiKey = apiKey.trim();
        this.model = model;
        this.enabled = enabled;

        this.dailyLimit = Math.max(0, dailyLimit);

        this.commentaryDailyLimit =
                Math.max(0, commentaryDailyLimit);

        this.minuteLimit = Math.max(1, minuteLimit);
    }

    // ==========================================
    // REPORT AI CONFIGURATION
    // ==========================================

    @PostConstruct
    public void reportConfiguration() {

        log.info(
                "Groq AI enabled: {}, model: {}",
                isEnabled(),
                model
        );
    }

    public boolean isEnabled() {

        return enabled && !apiKey.isBlank();
    }

    // ==========================================
    // CALL GROQ API
    // ==========================================

    public Optional<String> complete(
            Feature feature,
            String systemPrompt,
            String userPrompt,
            int maxTokens) {

        if (!isEnabled() ||
                !concurrentCalls.tryAcquire()) {

            return Optional.empty();
        }

        try {

            if (!reserveRequest(feature)) {
                return Optional.empty();
            }

            Map<String, Object> payload = Map.of(

                    "model", model,

                    "messages", List.of(

                            Map.of(
                                    "role", "system",
                                    "content", systemPrompt
                            ),

                            Map.of(
                                    "role", "user",
                                    "content", userPrompt
                            )
                    ),

                    "reasoning_effort", "low",

                    "include_reasoning", false,

                    "max_completion_tokens",
                    Math.max(128, Math.min(2048, maxTokens))
            );

            HttpRequest request =
                    HttpRequest.newBuilder(API_URL)

                            .timeout(Duration.ofSeconds(8))

                            .header(
                                    "Authorization",
                                    "Bearer " + apiKey
                            )

                            .header(
                                    "Content-Type",
                                    "application/json"
                            )

                            .POST(
                                    HttpRequest.BodyPublishers.ofString(
                                            json.writeValueAsString(payload)
                                    )
                            )

                            .build();

            HttpResponse<String> response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );

            // Handle AI rate limits

            if (response.statusCode() == 429) {

                long waitSeconds = response.headers()

                        .firstValue("Retry-After")

                        .map(this::parseRetrySeconds)

                        .orElse(60L);

                retryAfterMillis =
                        System.currentTimeMillis()
                                + waitSeconds * 1000L;

                log.warn(
                        "Groq quota reached; AI temporarily using fallback"
                );

                return Optional.empty();
            }

            // Handle other API errors

            if (response.statusCode() != 200) {

                log.warn(
                        "Groq {} request returned HTTP {}",
                        feature,
                        response.statusCode()
                );

                return Optional.empty();
            }

            // Extract generated response

            String content =
                    json.readTree(response.body())

                            .path("choices")
                            .path(0)
                            .path("message")
                            .path("content")
                            .asText("")
                            .trim();

            if (content.isBlank()) {
                return Optional.empty();
            }

            log.info(
                    "Groq AI completed: {}, model: {}",
                    feature,
                    model
            );

            return Optional.of(content);

        } catch (InterruptedException ex) {

            Thread.currentThread().interrupt();

            return Optional.empty();

        } catch (Exception ex) {

            // Do not log API keys, prompts or response bodies

            log.warn(
                    "Groq {} request failed: {}",
                    feature,
                    ex.getClass().getSimpleName()
            );

            return Optional.empty();

        } finally {

            concurrentCalls.release();
        }
    }

    // ==========================================
    // CONTROL AI REQUEST BUDGET
    // ==========================================

    private synchronized boolean reserveRequest(
            Feature feature) {

        LocalDate today =
                LocalDate.now(ZoneOffset.UTC);

        long now = System.currentTimeMillis();

        if (!today.equals(quotaDay)) {

            quotaDay = today;
            dailyCalls = 0;
            commentaryCalls = 0;
        }

        while (!recentCalls.isEmpty()
                && recentCalls.peekFirst()
                <= now - 60_000L) {

            recentCalls.removeFirst();
        }

        if (now < retryAfterMillis

                || dailyCalls >= dailyLimit

                || recentCalls.size() >= minuteLimit

                || (feature == Feature.COMMENTARY
                && commentaryCalls >= commentaryDailyLimit)) {

            return false;
        }

        dailyCalls++;

        recentCalls.addLast(now);

        if (feature == Feature.COMMENTARY) {

            commentaryCalls++;
        }

        return true;
    }

    // ==========================================
    // PARSE RATE LIMIT RETRY TIME
    // ==========================================

    private long parseRetrySeconds(String value) {

        try {

            return Math.max(
                    1,
                    Math.min(86_400, Long.parseLong(value))
            );

        } catch (NumberFormatException ex) {

            return 60L;
        }
    }
}
