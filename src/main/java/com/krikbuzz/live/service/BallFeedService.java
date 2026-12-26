package com.krikbuzz.live.service;

import com.krikbuzz.live.entity.Ball;
import com.krikbuzz.live.repository.MatchRepository;

import jakarta.persistence.EntityManager;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class BallFeedService {

    private final EntityManager entityManager;
    private final MatchRepository matchRepository;

    public BallFeedService(
            EntityManager entityManager,
            MatchRepository matchRepository) {

        this.entityManager = entityManager;
        this.matchRepository = matchRepository;
    }

    // ==========================================
    // GET DELIVERIES USING NUMERIC MATCH ID
    // ==========================================

    @Transactional(readOnly = true)
    public List<BallEvent> getBallsAfter(
            long matchId, long since) {

        return getBallsAfter(
                Long.toString(matchId), since, 0);
    }

    // ==========================================
    // GET DELIVERIES USING PUBLIC MATCH ID
    // ==========================================

    @Transactional(readOnly = true)
    public List<BallEvent> getBallsAfter(
            String matchId, long since) {

        return getBallsAfter(matchId, since, 0);
    }

    // ==========================================
    // SEQUENCED BALL FEED
    // ==========================================

    @Transactional(readOnly = true)
    public List<BallEvent> getBallsAfter(
            String matchId, long since, int limit) {

        if (since < 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "since must be non-negative");
        }

        boolean demo = "demo".equals(matchId);

        Object publicId;
        String condition;
        Object value;

        // Resolve continuous demo match

        if (demo) {

            publicId = "demo";

            condition = "b.innings.match.venue = :value";

            value = ContinuousDemoService.VENUE;

        } else {

            long id;

            try {

                id = Long.parseLong(matchId);

                if (id <= 0) {
                    throw new NumberFormatException();
                }

            } catch (NumberFormatException ex) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid match ID");
            }

            if (!matchRepository.existsById(id)) {

                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Match not found");
            }

            publicId = id;

            condition = "b.innings.match.id = :value";

            value = id;
        }

        // Retrieve stored balls in sequence order

        var query = entityManager.createQuery("""
                select b from Ball b
                join fetch b.innings
                join fetch b.batsman
                join fetch b.bowler
                where
                """ + condition + """
                  and b.id > :since
                order by b.id asc
                """, Ball.class)

                .setParameter("value", value)
                .setParameter("since", since);

        if (limit > 0) {

            query.setMaxResults(limit);
        }

        return query.getResultList()
                .stream()
                .map(ball -> toEvent(publicId, ball))
                .toList();
    }

    // ==========================================
    // CONVERT BALL ENTITY INTO WEBSOCKET EVENT
    // ==========================================

    public BallEvent toEvent(
            Object matchId, Ball ball) {

        String commentarySource =
                ball.getCommentarySource();

        // Maintain compatibility with old deliveries

        if (commentarySource == null ||
                commentarySource.isBlank()) {

            commentarySource = "LEGACY";
        }

        return new BallEvent(
                "ball",
                ball.getId(),
                matchId,
                ball.getInnings().getMatch().getId(),
                ball.getInnings().getInningsNumber(),
                ball.getOverNumber(),
                ball.getBallNumber(),
                ball.getBatsman().getName(),
                ball.getBowler().getName(),
                ball.getRuns(),
                ball.getExtraRuns(),
                ball.getExtraType(),
                ball.getRuns() + ball.getExtraRuns(),
                ball.isWicket(),
                ball.getWicketType(),
                ball.getCommentary(),
                commentarySource,
                ball.getRecordedAtEpochMs()
        );
    }

    // ==========================================
    // BALL EVENT RESPONSE
    // ==========================================

    public record BallEvent(
            String type,
            long seq,
            Object matchId,
            long roundId,
            int innings,
            int over,
            int ball,
            String batsman,
            String bowler,
            int runs,
            int extraRuns,
            String extraType,
            int totalRuns,
            boolean wicket,
            String wicketType,
            String commentary,
            String commentarySource,
            Long recordedAtEpochMs
    ) {}
}