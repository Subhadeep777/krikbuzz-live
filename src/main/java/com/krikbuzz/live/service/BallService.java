package com.krikbuzz.live.service;

import com.krikbuzz.live.entity.*;
import com.krikbuzz.live.repository.*;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class BallService {

    private static final Logger log =
            LoggerFactory.getLogger(BallService.class);

    private final LiveScorePublisher liveScorePublisher;

    private final AiCommentaryService aiCommentaryService;

    private final BallRepository ballRepository;
    private final InningsRepository inningsRepository;
    private final PlayerRepository playerRepository;
    private final MatchRepository matchRepository;

    private final PredictionEvaluationService
            predictionEvaluationService;

    public BallService(
            BallRepository ballRepository,
            InningsRepository inningsRepository,
            PlayerRepository playerRepository,
            MatchRepository matchRepository,
            LiveScorePublisher liveScorePublisher,
            PredictionEvaluationService predictionEvaluationService,
            AiCommentaryService aiCommentaryService) {

        this.ballRepository = ballRepository;
        this.inningsRepository = inningsRepository;
        this.playerRepository = playerRepository;
        this.matchRepository = matchRepository;
        this.liveScorePublisher = liveScorePublisher;

        this.predictionEvaluationService =
                predictionEvaluationService;

        this.aiCommentaryService = aiCommentaryService;
    }

    // ==========================================
    // RECORD A NEW DELIVERY
    // ==========================================

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Ball saveBall(Ball ball) {

        if (ball.getInnings() == null ||
                ball.getInnings().getId() == null ||
                ball.getBatsman() == null ||
                ball.getBatsman().getId() == null ||
                ball.getBowler() == null ||
                ball.getBowler().getId() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Innings, batsman and bowler are required");
        }

        // Acquire database row lock

        Innings innings = inningsRepository
                .findByIdForUpdate(ball.getInnings().getId())
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Innings not found"));

        Match match = innings.getMatch();

        Player batsman = playerRepository
                .findById(ball.getBatsman().getId())
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Batsman not found"));

        Player bowler = playerRepository
                .findById(ball.getBowler().getId())
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Bowler not found"));

        // Validate match status

        if (!"LIVE".equals(match.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Match is not LIVE");
        }

        // Validate innings status

        if (!"IN_PROGRESS".equals(innings.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Innings is not in progress");
        }

        // Determine maximum legal balls

        int maxBalls = getMaximumLegalBalls(
                match.getMatchFormat());

        if (innings.getTotalWickets() >= 10 ||
                innings.getLegalBalls() >= maxBalls) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Innings is already finished");
        }

        // Validate runs

        if (ball.getRuns() < 0 ||
                ball.getExtraRuns() < 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Runs cannot be negative");
        }

        String extraType = ball.getExtraType();

        if (extraType == null) {
            extraType = "NONE";
        }

        extraType = extraType.trim()
                .toUpperCase(Locale.ROOT);

        if (!List.of(
                "NONE",
                "WIDE",
                "NO_BALL",
                "BYE",
                "LEG_BYE"
        ).contains(extraType)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid extra type");
        }

        if ("NONE".equals(extraType)
                && ball.getExtraRuns() != 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid extra runs");
        }

        if (!"NONE".equals(extraType)
                && ball.getExtraRuns() < 1) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Extra runs must be positive");
        }

        if (List.of("WIDE", "BYE", "LEG_BYE")
                .contains(extraType)
                && ball.getRuns() != 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid batsman runs");
        }

        // Calculate target for limited-overs chase

        Integer target = null;

        boolean limitedOvers =
                "T20".equalsIgnoreCase(match.getMatchFormat()) ||
                        "ODI".equalsIgnoreCase(match.getMatchFormat());

        if (limitedOvers &&
                innings.getInningsNumber() == 2) {

            Innings firstInnings = inningsRepository
                    .findByMatchIdAndInningsNumber(
                            match.getId(), 1)
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST,
                                    "First innings not found"));

            if (!"COMPLETED".equals(
                    firstInnings.getStatus())) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "First innings must be completed");
            }

            target = firstInnings.getTotalRuns() + 1;

            if (innings.getTotalRuns() >= target) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Target has already been reached");
            }
        }

        // Set relationships

        ball.setId(null);
        ball.setInnings(innings);
        ball.setBatsman(batsman);
        ball.setBowler(bowler);
        ball.setExtraType(extraType);

        // Calculate over and ball number

        int legalBalls = innings.getLegalBalls();

        ball.setOverNumber(legalBalls / 6);

        ball.setBallNumber((legalBalls % 6) + 1);

        // Update total runs

        int totalRuns = ball.getRuns()
                + ball.getExtraRuns();

        innings.setTotalRuns(
                innings.getTotalRuns() + totalRuns);

        // Update extras

        innings.setExtras(
                innings.getExtras() + ball.getExtraRuns());

        // Check legal delivery

        boolean legalDelivery =
                !"WIDE".equals(extraType)
                        && !"NO_BALL".equals(extraType);

        if (legalDelivery) {

            innings.setLegalBalls(legalBalls + 1);
        }

        // Update wickets

        if (ball.isWicket()) {

            innings.setTotalWickets(
                    innings.getTotalWickets() + 1);
        }

        // Check innings completion conditions

        boolean allOut =
                innings.getTotalWickets() >= 10;

        boolean oversCompleted =
                innings.getLegalBalls() >= maxBalls;

        boolean targetReached =
                target != null &&
                        innings.getTotalRuns() >= target;

        // Automatically complete innings

        if (allOut || oversCompleted || targetReached) {

            innings.setStatus("COMPLETED");
        }

        // Determine match result in T20 or ODI

        if (limitedOvers &&
                innings.getInningsNumber() == 2 &&
                "COMPLETED".equals(innings.getStatus())) {

            determineMatchResult(
                    match, innings, target);
        }

        // Save updated innings

        inningsRepository.save(innings);

        // ==========================================
        // AI BALL-BY-BALL COMMENTARY
        // ==========================================

        // Generate immediate factual commentary.
        // Does not make an external AI API request.

        aiCommentaryService.applyImmediate(ball);

        // Save and flush delivery

        Ball savedBall =
                ballRepository.saveAndFlush(ball);

        // Capture immutable delivery data for background AI

        AiCommentaryService.Pending commentaryPending =
                aiCommentaryService.snapshot(savedBall);

        // ==========================================
        // AUTOMATIC FAN PREDICTION EVALUATION
        // ==========================================

        predictionEvaluationService.processDelivery(
                innings,
                savedBall
        );

        Long matchId = match.getId();

        // ==========================================
        // POST-COMMIT PROCESSING
        // ==========================================

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCommit() {

                                // Queue commentary for background AI
                                // Only after successful database commit

                                aiCommentaryService.enqueue(
                                        commentaryPending);

                                // Broadcast real-time score

                                try {

                                    liveScorePublisher
                                            .publishLiveScore(matchId);

                                } catch (RuntimeException ex) {

                                    log.error(
                                            "Score broadcast failed for match "
                                                    + matchId,
                                            ex
                                    );
                                }
                            }
                        });

        return savedBall;
    }

    // ==========================================
    // MAXIMUM LEGAL BALLS
    // ==========================================

    private int getMaximumLegalBalls(String format) {

        if ("T20".equalsIgnoreCase(format)) {

            return 120;
        }

        if ("ODI".equalsIgnoreCase(format)) {

            return 300;
        }

        // No fixed innings ball limit for Test cricket

        if ("TEST".equalsIgnoreCase(format)) {

            return Integer.MAX_VALUE;
        }

        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Unsupported match format");
    }

    // ==========================================
    // AUTOMATIC MATCH RESULT
    // ==========================================

    private void determineMatchResult(
            Match match,
            Innings secondInnings,
            int target) {

        int chasingRuns = secondInnings.getTotalRuns();

        int firstInningsRuns = target - 1;

        if (chasingRuns >= target) {

            // Chasing team wins

            match.setWinner(
                    secondInnings.getBattingTeam());

        } else if (chasingRuns < firstInningsRuns) {

            // Defending team wins

            match.setWinner(
                    secondInnings.getBowlingTeam());

        } else {

            // Match tied

            match.setWinner(null);
        }

        match.setStatus("COMPLETED");

        matchRepository.save(match);
    }

    // ==========================================
    // GET ALL DELIVERIES
    // ==========================================

    public List<Ball> getAllBalls() {

        return ballRepository.findAll();
    }

    // Get delivery by ID

    public Optional<Ball> getBallById(Long id) {

        return ballRepository.findById(id);
    }

    // Get all deliveries of an innings

    public List<Ball> getBallsByInnings(Long inningsId) {

        return ballRepository
                .findByInningsIdOrderByIdAsc(inningsId);
    }

    // Get deliveries of a particular over

    public List<Ball> getBallsByOver(
            Long inningsId,
            int overNumber) {

        return ballRepository
                .findByInningsIdAndOverNumberOrderByIdAsc(
                        inningsId, overNumber);
    }

    // Get batsman deliveries

    public List<Ball> getBallsByBatsman(Long batsmanId) {

        return ballRepository
                .findByBatsmanId(batsmanId);
    }

    // Get bowler deliveries

    public List<Ball> getBallsByBowler(Long bowlerId) {

        return ballRepository
                .findByBowlerId(bowlerId);
    }

    // Get latest delivery

    public Optional<Ball> getLatestBall(Long inningsId) {

        return ballRepository
                .findTopByInningsIdOrderByIdDesc(inningsId);
    }
}