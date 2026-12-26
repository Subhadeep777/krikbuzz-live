package com.krikbuzz.live.service;

import com.krikbuzz.live.dto.SimulationRequest;
import com.krikbuzz.live.dto.SimulationStatusDTO;
import com.krikbuzz.live.entity.Match;
import com.krikbuzz.live.repository.MatchRepository;

import jakarta.annotation.PreDestroy;
import jakarta.persistence.EntityManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.*;

@Service
public class ContinuousDemoService {

    public static final String VENUE =
            "Always Live Demo Ground";

    private static final Logger log =
            LoggerFactory.getLogger(ContinuousDemoService.class);

    private final DemoMatchService demoMatches;
    private final MatchSimulationService simulation;
    private final MatchRepository matches;
    private final EntityManager entityManager;
    private final boolean autoRun;

    private final ScheduledExecutorService executor =
            Executors.newSingleThreadScheduledExecutor(r -> {

                Thread thread =
                        new Thread(r, "continuous-demo");

                thread.setDaemon(true);

                return thread;
            });

    public ContinuousDemoService(
            DemoMatchService demoMatches,
            MatchSimulationService simulation,
            MatchRepository matches,
            EntityManager entityManager,
            @Value("${app.demo.autorun:false}")
            boolean autoRun) {

        this.demoMatches = demoMatches;
        this.simulation = simulation;
        this.matches = matches;
        this.entityManager = entityManager;
        this.autoRun = autoRun;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startLoop() {

        if (autoRun) {

            executor.scheduleWithFixedDelay(
                    this::tick,
                    0,
                    500,
                    TimeUnit.MILLISECONDS
            );
        }
    }

    private void tick() {

        try {

            if (Set.of("RUNNING", "PAUSED")
                    .contains(simulation.status().status())) {

                return;
            }

            ensureRunning();

        } catch (Exception ex) {

            log.warn(
                    "Continuous demo could not start", ex);

            try {

                Thread.sleep(3000);

            } catch (InterruptedException interrupted) {

                Thread.currentThread().interrupt();
            }
        }
    }

    public Optional<Match> latestDemo() {

        return entityManager.createQuery("""
                select m from Match m
                where m.venue = :venue
                order by m.id desc
                """, Match.class)

                .setParameter("venue", VENUE)
                .setMaxResults(1)
                .getResultList()
                .stream()
                .findFirst();
    }

    public long currentMatchId() {

        return latestDemo()
                .map(Match::getId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.SERVICE_UNAVAILABLE,
                                "Demo has not started"
                        ));
    }

    public SimulationStatusDTO ensureRunning() {

        synchronized (simulation) {

            var current = simulation.status();

            if (Set.of("RUNNING", "PAUSED")
                    .contains(current.status())) {

                if (current.matchId() != null &&
                        matches.findById(current.matchId())
                                .map(match ->
                                        VENUE.equals(match.getVenue()))
                                .orElse(false)) {

                    return current;
                }

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Another simulation is active"
                );
            }

            var previous = latestDemo();

            if (previous.isPresent() &&
                    "LIVE".equals(previous.get().getStatus())) {

                Match abandoned = previous.get();

                abandoned.setStatus("ABANDONED");

                matches.save(abandoned);
            }

            long matchId;

            if (previous.isEmpty()) {

                matchId = demoMatches
                        .createDemoMatch(VENUE)
                        .matchId();

            } else {

                matchId = demoMatches.createNextDemoRound(
                        previous.get());
            }

            log.info(
                    "Starting continuous demo round {}", matchId);

            return simulation.start(
                    new SimulationRequest(
                            matchId,
                            1500,
                            null
                    )
            );
        }
    }

    @PreDestroy
    public void shutdown() {

        executor.shutdownNow();
    }
}
