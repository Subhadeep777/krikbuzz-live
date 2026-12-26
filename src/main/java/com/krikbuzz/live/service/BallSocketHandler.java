package com.krikbuzz.live.service;

import com.krikbuzz.live.repository.MatchRepository;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import tools.jackson.databind.json.JsonMapper;

import java.util.*;
import java.util.concurrent.*;

@Component
public class BallSocketHandler extends TextWebSocketHandler {

    private static final Logger log =
            LoggerFactory.getLogger(BallSocketHandler.class);

    private final BallFeedService feed;
    private final MatchRepository matches;
    private final JsonMapper json;

    private final Map<String, Client> clients =
            new ConcurrentHashMap<>();

    private final ScheduledExecutorService executor =
            Executors.newSingleThreadScheduledExecutor(r -> {

                Thread t = new Thread(r, "ball-websocket-feed");

                t.setDaemon(true);

                return t;
            });

    public BallSocketHandler(
            BallFeedService feed,
            MatchRepository matches,
            JsonMapper json) {

        this.feed = feed;
        this.matches = matches;
        this.json = json;
    }

    @PostConstruct
    public void start() {

        executor.scheduleWithFixedDelay(
                this::broadcast,
                0,
                200,
                TimeUnit.MILLISECONDS
        );
    }

    @Override
    public void afterConnectionEstablished(
            WebSocketSession session) throws Exception {

        String matchId;
        long since;

        try {

            var params = UriComponentsBuilder
                    .fromUri(
                            Objects.requireNonNull(session.getUri())
                    )
                    .build()
                    .getQueryParams();

            matchId = params.getFirst("matchId");

            if (!"demo".equals(matchId)) {

                long numericId = Long.parseLong(matchId);

                if (numericId <= 0) {

                    throw new IllegalArgumentException(
                            "Invalid matchId");
                }

                matchId = Long.toString(numericId);
            }

            String cursor = params.getFirst("since");

            since = cursor == null
                    ? 0
                    : Long.parseLong(cursor);

            if (since < 0) {

                throw new IllegalArgumentException(
                        "Invalid parameters");
            }

        } catch (RuntimeException ex) {

            session.close(
                    CloseStatus.POLICY_VIOLATION
                            .withReason("Invalid matchId or since")
            );

            return;
        }

        if (!"demo".equals(matchId) &&
                !matches.existsById(
                        Long.parseLong(matchId))) {

            session.close(
                    CloseStatus.POLICY_VIOLATION
                            .withReason("Match not found")
            );

            return;
        }

        clients.put(
                session.getId(),
                new Client(session, matchId, since)
        );
    }

    private void broadcast() {

        Map<String, List<Client>> groups =
                new HashMap<>();

        for (Client client : clients.values()) {

            if (!client.session.isOpen()) {

                clients.remove(
                        client.session.getId(), client);

                continue;
            }

            groups.computeIfAbsent(
                    client.matchId,
                    ignored -> new ArrayList<>()
            ).add(client);
        }

        for (var group : groups.entrySet()) {

            try {

                long since = group.getValue()
                        .stream()
                        .mapToLong(client -> client.lastSeq)
                        .min()
                        .orElse(0);

                var events = feed.getBallsAfter(
                        group.getKey(),
                        since,
                        512
                );

                for (var event : events) {

                    String payload =
                            json.writeValueAsString(event);

                    for (Client client : group.getValue()) {

                        if (clients.get(client.session.getId())
                                != client ||
                                !client.session.isOpen() ||
                                event.seq() <= client.lastSeq) {

                            continue;
                        }

                        try {

                            client.session.sendMessage(
                                    new TextMessage(payload)
                            );

                            client.lastSeq = event.seq();

                        } catch (Exception ex) {

                            removeAndClose(
                                    client,
                                    CloseStatus.SERVER_ERROR
                            );
                        }
                    }
                }

            } catch (Exception ex) {

                log.warn(
                        "Ball WebSocket feed failed for match {}",
                        group.getKey(),
                        ex
                );
            }
        }
    }

    private void removeAndClose(
            Client client,
            CloseStatus status) {

        clients.remove(
                client.session.getId(), client);

        try {

            if (client.session.isOpen()) {

                client.session.close(status);
            }

        } catch (Exception ignored) {
        }
    }

    @Override
    protected void handleTextMessage(
            WebSocketSession session,
            TextMessage message) throws Exception {

        session.close(
                CloseStatus.POLICY_VIOLATION
                        .withReason("Read-only ball feed")
        );
    }

    @Override
    public void afterConnectionClosed(
            WebSocketSession session,
            CloseStatus status) {

        clients.remove(session.getId());
    }

    @Override
    public void handleTransportError(
            WebSocketSession session,
            Throwable exception) {

        Client client = clients.get(session.getId());

        if (client != null) {

            removeAndClose(
                    client,
                    CloseStatus.SERVER_ERROR
            );
        }
    }

    @PreDestroy
    public void shutdown() {

        executor.shutdownNow();

        for (Client client : clients.values()) {

            removeAndClose(
                    client,
                    CloseStatus.GOING_AWAY
            );
        }
    }

    private static class Client {

        final WebSocketSession session;

        final String matchId;

        long lastSeq;

        Client(
                WebSocketSession session,
                String matchId,
                long lastSeq) {

            this.session = session;
            this.matchId = matchId;
            this.lastSeq = lastSeq;
        }
    }
}