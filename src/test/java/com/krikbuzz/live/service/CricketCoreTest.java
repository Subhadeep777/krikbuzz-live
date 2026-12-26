package com.krikbuzz.live.service;

import com.krikbuzz.live.dto.PredictionRequest;
import com.krikbuzz.live.entity.*;
import com.krikbuzz.live.repository.*;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CricketCoreTest {

    private BallRepository balls;
    private InningsRepository inningsRepository;
    private PlayerRepository players;
    private MatchRepository matches;
    private PredictionRepository predictions;
    private UserRepository users;

    private PredictionEvaluationService evaluation;
    private LiveScorePublisher publisher;
    private GroqAiService groq;
    private AiCommentaryService commentary;

    private BallService ballService;
    private PredictionService predictionService;

    private Match match;
    private Innings innings;
    private Innings inningsReference;

    private Player batsman;
    private Player bowler;

    // ==========================================
    // TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        balls = mock(BallRepository.class);
        inningsRepository = mock(InningsRepository.class);
        players = mock(PlayerRepository.class);
        matches = mock(MatchRepository.class);
        predictions = mock(PredictionRepository.class);
        users = mock(UserRepository.class);

        evaluation = mock(PredictionEvaluationService.class);
        publisher = mock(LiveScorePublisher.class);
        groq = mock(GroqAiService.class);

        commentary = new AiCommentaryService(
                groq,
                mock(EntityManager.class),
                mock(PlatformTransactionManager.class),
                1800
        );

        ballService = new BallService(
                balls,
                inningsRepository,
                players,
                matches,
                publisher,
                evaluation,
                commentary
        );

        predictionService = new PredictionService(
                predictions,
                users,
                matches,
                inningsRepository,
                balls
        );

        match = mock(Match.class);

        when(match.getId()).thenReturn(1L);
        when(match.getStatus()).thenReturn("LIVE");
        when(match.getMatchFormat()).thenReturn("T20");

        innings = new Innings();

        innings.setMatch(match);
        innings.setInningsNumber(1);
        innings.setStatus("IN_PROGRESS");
        innings.setTotalRuns(0);
        innings.setTotalWickets(0);
        innings.setLegalBalls(0);
        innings.setExtras(0);

        inningsReference = mock(Innings.class);

        when(inningsReference.getId())
                .thenReturn(10L);

        batsman = mock(Player.class);

        when(batsman.getId()).thenReturn(20L);
        when(batsman.getName()).thenReturn("Test Batter");

        bowler = mock(Player.class);

        when(bowler.getId()).thenReturn(30L);
        when(bowler.getName()).thenReturn("Test Bowler");

        when(inningsRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(innings));

        when(players.findById(20L))
                .thenReturn(Optional.of(batsman));

        when(players.findById(30L))
                .thenReturn(Optional.of(bowler));

        when(balls.saveAndFlush(any(Ball.class)))
                .thenAnswer(invocation -> {

                    Ball saved = invocation.getArgument(0);

                    saved.setId(100L);

                    return saved;
                });

        // Simulate transaction synchronization

        TransactionSynchronizationManager
                .initSynchronization();
    }

    @AfterEach
    void tearDown() {

        if (TransactionSynchronizationManager
                .isSynchronizationActive()) {

            TransactionSynchronizationManager
                    .clearSynchronization();
        }

        commentary.shutdown();
    }

    private Ball delivery(
            int runs,
            String extraType,
            int extraRuns) {

        Ball ball = new Ball();

        ball.setInnings(inningsReference);
        ball.setBatsman(batsman);
        ball.setBowler(bowler);

        ball.setRuns(runs);
        ball.setExtraType(extraType);
        ball.setExtraRuns(extraRuns);

        return ball;
    }

    // ==========================================
    // TEST 1: VALID PREDICTION BUCKETS
    // ==========================================

    @Test
    void acceptsContractPredictionBuckets() {

        assertEquals(
                PredictionBucket.LOW,
                PredictionBucket.fromJson("0-5")
        );

        assertEquals(
                PredictionBucket.MEDIUM,
                PredictionBucket.fromJson("6-10")
        );

        assertEquals(
                PredictionBucket.HIGH,
                PredictionBucket.fromJson("11+")
        );

        assertEquals(
                PredictionBucket.MEDIUM,
                PredictionBucket.fromJson("medium")
        );
    }

    // ==========================================
    // TEST 2: INVALID PREDICTION BUCKET
    // ==========================================

    @Test
    void rejectsInvalidPredictionBucket() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PredictionBucket.fromJson("21-30")
        );
    }

    // ==========================================
    // TEST 3: BOUNDARY AND POST-COMMIT BROADCAST
    // ==========================================

    @Test
    void boundaryUpdatesRunsAndLegalBalls() {

        Ball saved = ballService.saveBall(
                delivery(4, "NONE", 0)
        );

        assertEquals(4, innings.getTotalRuns());

        assertEquals(1, innings.getLegalBalls());

        assertEquals(0, innings.getExtras());

        assertEquals(0, saved.getOverNumber());

        assertEquals(1, saved.getBallNumber());

        verify(evaluation)
                .processDelivery(innings, saved);

        verifyNoInteractions(publisher);

        // Manually exercise registered post-commit actions

        TransactionSynchronizationManager
                .getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);

        verify(publisher)
                .publishLiveScore(1L);
    }

    // ==========================================
    // TEST 4: WIDE DELIVERY
    // ==========================================

    @Test
    void wideAddsExtraWithoutConsumingLegalBall() {

        ballService.saveBall(
                delivery(0, "WIDE", 1)
        );

        assertEquals(1, innings.getTotalRuns());

        assertEquals(1, innings.getExtras());

        assertEquals(0, innings.getLegalBalls());
    }

    // ==========================================
    // TEST 5: NO-BALL DELIVERY
    // ==========================================

    @Test
    void noBallAddsBatterRunsAndExtra() {

        ballService.saveBall(
                delivery(4, "NO_BALL", 1)
        );

        assertEquals(5, innings.getTotalRuns());

        assertEquals(1, innings.getExtras());

        assertEquals(0, innings.getLegalBalls());
    }

    // ==========================================
    // TEST 6: WICKET DELIVERY
    // ==========================================

    @Test
    void wicketIncreasesWicketCount() {

        Ball ball = delivery(0, "NONE", 0);

        ball.setWicket(true);
        ball.setWicketType("BOWLED");

        ballService.saveBall(ball);

        assertEquals(1, innings.getTotalWickets());

        assertEquals(1, innings.getLegalBalls());

        assertEquals(0, innings.getTotalRuns());
    }

    // ==========================================
    // TEST 7: T20 INNINGS COMPLETION
    // ==========================================

    @Test
    void t20InningsCompletesAt120LegalBalls() {

        innings.setLegalBalls(119);

        ballService.saveBall(
                delivery(0, "NONE", 0)
        );

        assertEquals(120, innings.getLegalBalls());

        assertEquals(
                "COMPLETED",
                innings.getStatus()
        );
    }

    // ==========================================
    // TEST 8: INVALID RUNS
    // ==========================================

    @Test
    void negativeRunsAreRejectedWithoutSaving() {

        ResponseStatusException error = assertThrows(

                ResponseStatusException.class,

                () -> ballService.saveBall(
                        delivery(-1, "NONE", 0)
                )
        );

        assertEquals(
                400,
                error.getStatusCode().value()
        );

        verify(balls, never())
                .saveAndFlush(any(Ball.class));
    }

    // ==========================================
    // TEST 9: AI COMMENTARY FALLBACK
    // ==========================================

    @Test
    void commentaryFallbackUsesRecordedFactsWithoutApiCall() {

        Ball ball = delivery(6, "NONE", 0);

        commentary.applyImmediate(ball);

        assertEquals(
                "FALLBACK",
                ball.getCommentarySource()
        );

        assertTrue(
                ball.getCommentary().contains("Test Batter")
        );

        assertTrue(
                ball.getCommentary().contains("Test Bowler")
        );

        assertTrue(
                ball.getCommentary().contains("6 runs")
        );

        verify(groq, never()).complete(
                any(GroqAiService.Feature.class),
                anyString(),
                anyString(),
                anyInt()
        );
    }

    // ==========================================
    // PREDICTION TEST SETUP
    // ==========================================

    private PredictionRequest predictionRequest() {

        User user = mock(User.class);

        when(user.getId()).thenReturn(50L);

        when(users.findByEmail("fan@example.com"))
                .thenReturn(Optional.of(user));

        when(matches.existsById(1L))
                .thenReturn(true);

        when(inningsReference.getMatch())
                .thenReturn(match);

        when(inningsReference.getStatus())
                .thenReturn("IN_PROGRESS");

        when(inningsRepository
                .findByMatchAndNumberForUpdate(1L, 1))

                .thenReturn(Optional.of(inningsReference));

        PredictionRequest request = new PredictionRequest();

        request.setInnings(1);

        request.setOver(1);

        request.setBucket(PredictionBucket.MEDIUM);

        return request;
    }

    // ==========================================
    // TEST 10: DUPLICATE PREDICTION
    // ==========================================

    @Test
    void duplicatePredictionIsRejected() {

        PredictionRequest request = predictionRequest();

        when(predictions
                .existsByUserIdAndInningsIdAndOverNumber(
                        50L,
                        10L,
                        1
                ))
                .thenReturn(true);

        ResponseStatusException error = assertThrows(

                ResponseStatusException.class,

                () -> predictionService.submitPrediction(
                        1L,
                        "fan@example.com",
                        request
                )
        );

        assertEquals(
                409,
                error.getStatusCode().value()
        );

        verify(predictions, never())
                .saveAndFlush(any(Prediction.class));
    }

    // ==========================================
    // TEST 11: PREDICTION LOCK
    // ==========================================

    @Test
    void predictionLocksAfterFirstLegalBall() {

        PredictionRequest request = predictionRequest();

        when(inningsReference.getLegalBalls())
                .thenReturn(1);

        ResponseStatusException error = assertThrows(

                ResponseStatusException.class,

                () -> predictionService.submitPrediction(
                        1L,
                        "fan@example.com",
                        request
                )
        );

        assertEquals(
                400,
                error.getStatusCode().value()
        );

        verify(predictions, never())
                .saveAndFlush(any(Prediction.class));
    }

    // ==========================================
    // TEST 12: WIDE DELIVERY ALSO LOCKS PREDICTION
    // ==========================================

    @Test
    void firstWideAlsoLocksPredictionForCurrentOver() {

        PredictionRequest request = predictionRequest();

        when(inningsReference.getLegalBalls())
                .thenReturn(0);

        when(balls.findByInningsIdOrderByIdAsc(10L))
                .thenReturn(
                        List.of(delivery(0, "WIDE", 1))
                );

        ResponseStatusException error = assertThrows(

                ResponseStatusException.class,

                () -> predictionService.submitPrediction(
                        1L,
                        "fan@example.com",
                        request
                )
        );

        assertEquals(
                400,
                error.getStatusCode().value()
        );

        verify(predictions, never())
                .saveAndFlush(any(Prediction.class));
    }
}