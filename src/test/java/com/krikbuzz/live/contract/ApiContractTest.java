
package com.krikbuzz.live.contract;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(
        named = "api.contract",
        matches = "true"
)
class ApiContractTest {

    private static final String BASE =
            "http://localhost:8080";

    private static final String DEMO =
            "/api/matches/demo";

    private final JsonMapper json =
            JsonMapper.builder().build();

    private final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

    // ==========================================
    // TEST 1: HEALTH ENDPOINT
    // ==========================================

    @Test
    void healthEndpointWorks() throws Exception {

        assertEquals(
                "ok",
                get("/api/health")
                        .path("status")
                        .asText()
        );
    }

    // ==========================================
    // TEST 2: MATCH DISCOVERY
    // ==========================================

    @Test
    void demoAndNumericMatchesAreDiscoverable()
            throws Exception {

        JsonNode demo = get(DEMO);

        assertEquals(
                "demo",
                demo.path("id").asText()
        );

        assertTrue(demo.path("roundId").asLong() > 0);

        assertTrue(demo.path("team1").isObject());

        assertTrue(demo.path("team2").isObject());

        JsonNode matches = get("/api/matches");

        assertTrue(matches.isArray());

        boolean found = false;

        for (JsonNode match : matches) {

            if ("demo".equals(
                    match.path("id").asText())) {

                found = true;
            }
        }

        assertTrue(
                found,
                "Demo alias missing from match list"
        );

        JsonNode numeric =
                get("/api/matches?numericOnly=true");

        assertTrue(numeric.isArray());

        assertTrue(numeric.size() > 0);

        for (JsonNode match : numeric) {

            assertTrue(
                    match.path("id").isIntegralNumber()
            );
        }
    }

    // ==========================================
    // TEST 3: BALL REPLAY AND CURSOR
    // ==========================================

    @Test
    void ballReplayIsOrderedAndCursorIsExclusive()
            throws Exception {

        long roundId = get(DEMO)
                .path("roundId")
                .asLong();

        String path =
                "/api/matches/" + roundId
                        + "/balls?since=";

        JsonNode balls =
                get(path + "0").path("balls");

        // Wait if a new demo round has just started.

        for (int i = 0;
             balls.isArray()
                     && balls.size() == 0
                     && i < 12;
             i++) {

            Thread.sleep(1000);

            balls = get(path + "0")
                    .path("balls");
        }

        assertTrue(balls.isArray());

        assertTrue(
                balls.size() > 0,
                "No balls in the demo round"
        );

        long first = balls.path(0)
                .path("seq")
                .asLong();

        assertTrue(first > 0);

        JsonNode replay = get(
                DEMO + "/balls?since=" + (first - 1)
        ).path("balls");

        assertTrue(replay.isArray());

        assertTrue(replay.size() > 0);

        assertEquals(
                first,
                replay.path(0)
                        .path("seq")
                        .asLong()
        );

        long previous = first - 1;

        for (JsonNode ball : replay) {

            long seq = ball.path("seq").asLong();

            assertTrue(
                    seq > previous,
                    "Sequence must increase"
            );

            assertEquals(
                    "ball",
                    ball.path("type").asText()
            );

            assertEquals(
                    "demo",
                    ball.path("matchId").asText()
            );

            assertTrue(
                    ball.path("roundId").asLong() > 0
            );

            assertEquals(
                    ball.path("runs").asInt()
                            + ball.path("extraRuns").asInt(),
                    ball.path("totalRuns").asInt()
            );

            assertFalse(
                    ball.path("commentary")
                            .asText("")
                            .isBlank()
            );

            previous = seq;
        }

        // Cursor must exclude already received balls.

        JsonNode afterFirst = get(
                DEMO + "/balls?since=" + first
        ).path("balls");

        assertTrue(afterFirst.isArray());

        for (JsonNode ball : afterFirst) {

            assertTrue(
                    ball.path("seq").asLong() > first
            );
        }

        // Future cursor must return an empty array.

        JsonNode empty = get(
                DEMO + "/balls?since=" + Long.MAX_VALUE
        ).path("balls");

        assertTrue(empty.isArray());

        assertEquals(0, empty.size());
    }

    // ==========================================
    // TEST 4: INVALID CURSOR
    // ==========================================

    @Test
    void invalidCursorIsRejected()
            throws Exception {

        send(
                "GET",
                DEMO + "/balls?since=-1",
                null,
                null,
                400
        );
    }

    // ==========================================
    // TEST 5: PUBLIC FAN APIs
    // ==========================================

    @Test
    void publicFanApisWork()
            throws Exception {

        assertTrue(
                get(DEMO + "/leaderboard").isArray()
        );

        assertTrue(
                get(DEMO + "/chat").isArray()
        );

        String question = "current score";

        JsonNode answer = json.readTree(
                send(
                        "POST",
                        DEMO + "/ask",
                        Map.of("question", question),
                        null,
                        200
                ).body()
        );

        assertEquals(
                question,
                answer.path("question").asText()
        );

        assertTrue(
                answer.path("matchId").asLong() > 0
        );

        assertFalse(
                answer.path("answer")
                        .asText("")
                        .isBlank()
        );
    }

    // ==========================================
    // TEST 6: ANONYMOUS USER RESTRICTIONS
    // ==========================================

    @Test
    void anonymousUsersCannotSimulateOrReadPrivatePredictions()
            throws Exception {

        send(
                "POST",
                DEMO + "/simulate",
                Map.of(),
                null,
                401
        );

        send(
                "GET",
                DEMO + "/predictions/me",
                null,
                null,
                401
        );
    }

    // ==========================================
    // TEST 7: AUTHENTICATION AND FAN PERMISSIONS
    // ==========================================

    @Test
    void signupLoginAndFanPermissionsWork()
            throws Exception {

        String email =
                "contract-"
                        + UUID.randomUUID()
                        + "@example.com";

        String password =
                "Test!7a" + UUID.randomUUID()
                        .toString().substring(0, 10);

        // Create a unique test account.

        JsonNode signup = json.readTree(
                send(
                        "POST",
                        "/api/auth/signup",
                        Map.of(
                                "name", "API Contract Fan",
                                "email", email,
                                "password", password
                        ),
                        null,
                        201
                ).body()
        );

        assertFalse(
                signup.path("token")
                        .asText("")
                        .isBlank()
        );

        assertEquals(
                "FAN",
                signup.path("user")
                        .path("role")
                        .asText()
        );

        // Login with the newly created account.

        JsonNode login = json.readTree(
                send(
                        "POST",
                        "/api/auth/login",
                        Map.of(
                                "email", email,
                                "password", password
                        ),
                        null,
                        200
                ).body()
        );

        String token =
                login.path("token").asText("");

        assertFalse(token.isBlank());

        assertEquals(
                "FAN",
                login.path("user")
                        .path("role")
                        .asText()
        );

        // Authenticated FAN can read predictions.

        JsonNode predictions = json.readTree(
                send(
                        "GET",
                        DEMO + "/predictions/me",
                        null,
                        token,
                        200
                ).body()
        );

        assertTrue(predictions.isArray());

        assertEquals(0, predictions.size());

        // FAN must not control simulation.

        send(
                "POST",
                DEMO + "/simulate",
                Map.of(),
                token,
                403
        );
    }

    // ==========================================
    // HELPER: GET JSON
    // ==========================================

    private JsonNode get(String path)
            throws Exception {

        return json.readTree(
                send(
                        "GET",
                        path,
                        null,
                        null,
                        200
                ).body()
        );
    }

    // ==========================================
    // HELPER: HTTP REQUEST
    // ==========================================

    private HttpResponse<String> send(
            String method,
            String path,
            Map<String, ?> body,
            String token,
            int expectedStatus
    ) throws Exception {

        HttpRequest.Builder request =
                HttpRequest.newBuilder()
                        .uri(URI.create(BASE + path))
                        .timeout(Duration.ofSeconds(30))
                        .header(
                                "Accept",
                                "application/json"
                        );

        if (token != null) {

            request.header(
                    "Authorization",
                    "Bearer " + token
            );
        }

        if (body == null) {

            request.method(
                    method,
                    HttpRequest.BodyPublishers.noBody()
            );

        } else {

            request.header(
                    "Content-Type",
                    "application/json"
            );

            request.method(
                    method,
                    HttpRequest.BodyPublishers.ofString(
                            json.writeValueAsString(body)
                    )
            );
        }

        HttpResponse<String> response =
                client.send(
                        request.build(),
                        HttpResponse.BodyHandlers.ofString()
                );

        assertEquals(
                expectedStatus,
                response.statusCode(),
                method + " " + path
                        + " returned unexpected HTTP status"
        );

        return response;
    }
}
