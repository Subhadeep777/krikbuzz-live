package com.krikbuzz.live.service;

import com.krikbuzz.live.dto.SimulationRequest;
import com.krikbuzz.live.dto.SimulationStatusDTO;
import com.krikbuzz.live.entity.*;
import com.krikbuzz.live.repository.*;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.concurrent.*;

@Service
public class MatchSimulationService {

    private static final Logger log =
            LoggerFactory.getLogger(MatchSimulationService.class);

    private final MatchRepository matchRepository;
    private final InningsRepository inningsRepository;
    private final PlayerRepository playerRepository;
    private final InningsService inningsService;
    private final BallService ballService;
    private final TransactionTemplate transaction;

    private final ScheduledExecutorService executor =
            Executors.newSingleThreadScheduledExecutor(r -> {

                Thread thread =
                        new Thread(r, "match-simulator");

                thread.setDaemon(true);

                return thread;
            });

    private ScheduledFuture<?> task;

    private long generation;

    private Job job;

    public MatchSimulationService(
            MatchRepository matchRepository,
            InningsRepository inningsRepository,
            PlayerRepository playerRepository,
            InningsService inningsService,
            BallService ballService,
            PlatformTransactionManager transactionManager) {

        this.matchRepository = matchRepository;
        this.inningsRepository = inningsRepository;
        this.playerRepository = playerRepository;
        this.inningsService = inningsService;
        this.ballService = ballService;

        this.transaction =
                new TransactionTemplate(transactionManager);

        this.transaction.setIsolationLevel(
                TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    // ==========================================
    // SIMULATION STATE
    // ==========================================

    private static class Job {

        Long matchId;

        int intervalMillis;

        long seed;

        Random random;

        String status = "RUNNING";

        String message = "Simulation running";

        Map<Long, List<Player>> lineups;

        List<Player> batting;

        List<Player> bowling;

        Long inningsId;

        int inningsNumber;

        int deliveriesGenerated;

        int runs;

        int wickets;

        int legalBalls;

        int extras;

        int striker;

        int nonStriker;

        int nextBatter;

        boolean freeHit;

        boolean inningsComplete;

        Job(
                Long matchId,
                int intervalMillis,
                long seed,
                Map<Long, List<Player>> lineups) {

            this.matchId = matchId;
            this.intervalMillis = intervalMillis;
            this.seed = seed;
            this.random = new Random(seed);
            this.lineups = lineups;
        }
    }

    // ==========================================
    // START SIMULATION
    // ==========================================

    public synchronized SimulationStatusDTO start(
            SimulationRequest request) {

        if (job != null &&
                Set.of("RUNNING", "PAUSED").contains(job.status)) {

            throw conflict(
                    "A simulation is already active");
        }

        if (request == null ||
                request.matchId() == null) {

            throw badRequest("Match ID is required");
        }

        int delay = request.intervalMillis() == null
                ? 1000 : request.intervalMillis();

        if (delay < 250 || delay > 10000) {

            throw badRequest(
                    "Interval must be 250 to 10000 milliseconds");
        }

        Match match = findMatch(request.matchId());

        if (!"LIVE".equals(match.getStatus())) {

            throw badRequest(
                    "Start a LIVE demo match first");
        }

        if (!"T20".equalsIgnoreCase(match.getMatchFormat()) &&
                !"ODI".equalsIgnoreCase(match.getMatchFormat())) {

            throw badRequest(
                    "Simulation supports T20 and ODI only");
        }

        if (match.getTossWinner() == null ||
                !Set.of("BAT", "BOWL").contains(
                        Objects.toString(
                                match.getTossDecision(), ""))) {

            throw badRequest("Record the toss first");
        }

        List<Player> players =
                playerRepository.findAll();

        Long team1 = match.getTeam1().getId();

        Long team2 = match.getTeam2().getId();

        Map<Long, List<Player>> lineups = Map.of(

                team1,
                selectLineup(players, team1),

                team2,
                selectLineup(players, team2)
        );

        if (inningsRepository
                .existsByMatchIdAndInningsNumber(
                        match.getId(), 2)) {

            throw badRequest("Use a fresh demo match");
        }

        Innings first = inningsRepository

                .findByMatchIdAndInningsNumber(
                        match.getId(), 1)

                .orElseGet(() ->
                        createFirstInnings(match));

        if (!"IN_PROGRESS".equals(first.getStatus()) ||
                first.getLegalBalls() != 0 ||
                first.getTotalRuns() != 0 ||
                first.getTotalWickets() != 0 ||
                first.getExtras() != 0 ||
                ballService.getLatestBall(
                        first.getId()).isPresent()) {

            throw badRequest(
                    "Use a fresh match with no deliveries");
        }

        long seed = request.seed() == null

                ? ThreadLocalRandom.current().nextLong()

                : request.seed();

        Job next = new Job(
                match.getId(),
                delay,
                seed,
                lineups);

        configureInnings(next, first);

        job = next;

        schedule();

        return status();
    }

    // ==========================================
    // PAUSE SIMULATION
    // ==========================================

    public synchronized SimulationStatusDTO pause() {

        requireStatus("RUNNING");

        cancel();

        job.status = "PAUSED";

        job.message = "Simulation paused";

        return status();
    }

    // ==========================================
    // RESUME SIMULATION
    // ==========================================

    public synchronized SimulationStatusDTO resume() {

        requireStatus("PAUSED");

        job.status = "RUNNING";

        job.message = "Simulation resumed";

        schedule();

        return status();
    }

    // ==========================================
    // STOP SIMULATION
    // ==========================================

    public synchronized SimulationStatusDTO stop() {

        if (job == null ||
                !Set.of("RUNNING", "PAUSED")
                        .contains(job.status)) {

            throw conflict("No active simulation");
        }

        cancel();

        job.status = "STOPPED";

        job.message =
                "Simulation stopped; saved deliveries retained";

        return status();
    }

    // ==========================================
    // GET SIMULATION STATUS
    // ==========================================

    public synchronized SimulationStatusDTO status() {

        if (job == null) {

            return new SimulationStatusDTO(
                    null,
                    "IDLE",
                    0,
                    0,
                    0,
                    0,
                    0,
                    0,
                    null,
                    "No simulation started");
        }

        return new SimulationStatusDTO(

                job.matchId,

                job.status,

                job.inningsNumber,

                job.deliveriesGenerated,

                job.runs,

                job.wickets,

                job.legalBalls,

                job.intervalMillis,

                job.seed,

                job.message
        );
    }

    private void requireStatus(String status) {

        if (job == null ||
                !status.equals(job.status)) {

            throw conflict(
                    "Simulation is not " + status);
        }
    }

    // ==========================================
    // SCHEDULE AUTOMATIC DELIVERIES
    // ==========================================

    private void schedule() {

        long version = ++generation;

        task = executor.scheduleWithFixedDelay(

                () -> tick(version),

                job.intervalMillis,

                job.intervalMillis,

                TimeUnit.MILLISECONDS
        );
    }

    private void cancel() {

        ++generation;

        if (task != null) {

            task.cancel(false);

            task = null;
        }
    }

    // ==========================================
    // EXECUTE NEXT DELIVERY
    // ==========================================

    private synchronized void tick(long version) {

        if (version != generation ||
                job == null ||
                !"RUNNING".equals(job.status)) {

            return;
        }

        try {

            // Automatically begin second innings.

            if (job.inningsComplete) {

                startChase(job);
            }

            Ball result = transaction.execute(status -> {

                Innings locked = inningsRepository

                        .findByIdForUpdate(job.inningsId)

                        .orElseThrow(() ->
                                badRequest("Innings not found"));

                // Prevent conflicting manual score updates.

                if (!"IN_PROGRESS".equals(locked.getStatus()) ||

                        !job.matchId.equals(
                                locked.getMatch().getId()) ||

                        job.runs != locked.getTotalRuns() ||

                        job.wickets != locked.getTotalWickets() ||

                        job.legalBalls != locked.getLegalBalls() ||

                        job.extras != locked.getExtras()) {

                    throw conflict(
                            "Innings changed outside the simulator");
                }

                Ball delivery =
                        generateBall(job, locked);

                // Reuse existing scoring engine.
                // Automatically evaluates predictions.
                // Automatically broadcasts live scores.

                return ballService.saveBall(delivery);
            });

            if (result == null) {

                throw new IllegalStateException(
                        "Delivery not saved");
            }

            applyResult(job, result);

            // Automatically finish completed match.

            if (job.inningsComplete &&
                    job.inningsNumber == 2) {

                cancel();

                job.status = "COMPLETED";

                job.message =
                        "Match simulation completed";
            }

        } catch (Exception ex) {

            log.error(
                    "Simulation failed for match " +
                            job.matchId,
                    ex);

            cancel();

            job.status = "FAILED";

            job.message = ex.getMessage() == null

                    ? "Simulation failed"

                    : ex.getMessage();
        }
    }

    // ==========================================
    // FIND MATCH
    // ==========================================

    private Match findMatch(Long matchId) {

        return matchRepository.findById(matchId)

                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Match not found"));
    }

    // ==========================================
    // CREATE FIRST INNINGS USING TOSS
    // ==========================================

    private Innings createFirstInnings(Match match) {

        Team tossWinner = match.getTossWinner();

        Team other = tossWinner.getId().equals(
                match.getTeam1().getId())

                ? match.getTeam2()

                : match.getTeam1();

        boolean bat =
                "BAT".equals(match.getTossDecision());

        return createInnings(

                match,

                1,

                bat ? tossWinner : other,

                bat ? other : tossWinner
        );
    }

    // ==========================================
    // CREATE INNINGS
    // ==========================================

    private Innings createInnings(
            Match match,
            int number,
            Team batting,
            Team bowling) {

        Innings innings = new Innings();

        innings.setMatch(match);

        innings.setInningsNumber(number);

        innings.setBattingTeam(batting);

        innings.setBowlingTeam(bowling);

        return inningsService.saveInnings(innings);
    }

    // ==========================================
    // AUTOMATICALLY START SECOND INNINGS
    // ==========================================

    private void startChase(Job current) {

        if (current.inningsNumber != 1) {

            throw conflict(
                    "Unexpected completed innings");
        }

        Innings first = inningsRepository

                .findById(current.inningsId)

                .orElseThrow(() ->
                        badRequest("First innings not found"));

        Match match = findMatch(current.matchId);

        Innings second = createInnings(

                match,

                2,

                first.getBowlingTeam(),

                first.getBattingTeam()
        );

        configureInnings(current, second);

        current.message = "Second innings started";
    }

    // ==========================================
    // INITIALIZE INNINGS STATE
    // ==========================================

    private void configureInnings(
            Job current,
            Innings innings) {

        current.inningsId = innings.getId();

        current.inningsNumber =
                innings.getInningsNumber();

        current.runs =
                innings.getTotalRuns();

        current.wickets =
                innings.getTotalWickets();

        current.legalBalls =
                innings.getLegalBalls();

        current.extras =
                innings.getExtras();

        current.batting = current.lineups.get(

                innings.getBattingTeam().getId()
        );

        // Select five bowlers for rotation.

        current.bowling = current.lineups.get(

                        innings.getBowlingTeam().getId())

                .stream()

                .sorted(Comparator.comparingInt(

                                (Player p) ->
                                        bowlingPriority(p))

                        .thenComparing(Player::getId))

                .limit(5)

                .toList();

        // Opening batsmen.

        current.striker = 0;

        current.nonStriker = 1;

        current.nextBatter = 2;

        current.freeHit = false;

        current.inningsComplete = false;
    }

    // ==========================================
    // SELECT PLAYING XI
    // ==========================================

    private List<Player> selectLineup(
            List<Player> players,
            Long teamId) {

        List<Player> lineup = players.stream()

                .filter(p ->
                        p.getTeam() != null &&
                                teamId.equals(p.getTeam().getId()))

                .sorted(Comparator.comparingInt(

                                (Player p) ->
                                        battingPriority(p))

                        .thenComparing(Player::getId))

                .limit(11)

                .toList();

        if (lineup.size() < 11) {

            throw badRequest(
                    "Team " + teamId +
                            " needs at least 11 players");
        }

        return lineup;
    }

    // ==========================================
    // BATTING ORDER PRIORITY
    // ==========================================

    private int battingPriority(Player player) {

        String role = String.valueOf(
                        player.getRole())

                .toUpperCase(Locale.ROOT);

        if (role.contains("BAT") ||
                role.contains("KEEPER")) {

            return 0;
        }

        if (role.contains("ALL")) {

            return 1;
        }

        return 2;
    }

    // ==========================================
    // BOWLING PRIORITY
    // ==========================================

    private int bowlingPriority(Player player) {

        String role = String.valueOf(
                        player.getRole())

                .toUpperCase(Locale.ROOT);

        if (role.contains("BOWL")) {

            return 0;
        }

        if (role.contains("ALL")) {

            return 1;
        }

        return 2;
    }

    // ==========================================
    // GENERATE RANDOM CRICKET DELIVERY
    // ==========================================

    private Ball generateBall(
            Job current,
            Innings innings) {

        Player batsman = current.batting.get(
                current.striker);

        int overIndex = current.legalBalls / 6;

        Player bowler = current.bowling.get(

                overIndex % current.bowling.size()
        );

        Ball ball = new Ball();

        ball.setInnings(innings);

        ball.setBatsman(batsman);

        ball.setBowler(bowler);

        ball.setRuns(0);

        ball.setExtraRuns(0);

        ball.setExtraType("NONE");

        ball.setWicket(false);

        int roll = current.random.nextInt(100);

        // Do not generate bowled, caught or LBW
        // dismissals during free hits.

        if (current.freeHit &&
                roll >= 89 &&
                roll <= 93) {

            roll = 0;
        }

        String description;

        // Dot ball

        if (roll < 24) {

            description = "No run.";

            // Single

        } else if (roll < 54) {

            ball.setRuns(1);

            description = "1 run.";

            // Double

        } else if (roll < 66) {

            ball.setRuns(2);

            description = "2 runs.";

            // Three runs

        } else if (roll < 68) {

            ball.setRuns(3);

            description = "3 runs.";

            // FOUR

        } else if (roll < 82) {

            ball.setRuns(4);

            description = "FOUR!";

            // SIX

        } else if (roll < 89) {

            ball.setRuns(6);

            description = "SIX!";

            // WICKET

        } else if (roll < 94) {

            String[] types = {
                    "BOWLED",
                    "CAUGHT",
                    "LBW"
            };

            String type = types[
                    current.random.nextInt(types.length)
                    ];

            ball.setWicket(true);

            ball.setWicketType(type);

            description = "WICKET! " + type;

            // WIDE

        } else if (roll < 97) {

            ball.setExtraType("WIDE");

            ball.setExtraRuns(1);

            description = "WIDE!";

            // NO BALL

        } else if (roll < 98) {

            ball.setExtraType("NO_BALL");

            ball.setExtraRuns(1);

            description = "NO BALL! Free hit next.";

            // BYE

        } else if (roll < 99) {

            ball.setExtraType("BYE");

            ball.setExtraRuns(1);

            description = "1 bye.";

            // LEG BYE

        } else {

            ball.setExtraType("LEG_BYE");

            ball.setExtraRuns(1);

            description = "1 leg bye.";
        }

        // Generate automatic commentary.

        ball.setCommentary(

                bowler.getName() +

                        " to " +

                        batsman.getName() +

                        ", " +

                        description
        );

        return ball;
    }

    // ==========================================
    // UPDATE STRIKER AFTER DELIVERY
    // ==========================================

    private void applyResult(
            Job current,
            Ball ball) {

        Innings innings = ball.getInnings();

        current.deliveriesGenerated++;

        current.runs = innings.getTotalRuns();

        current.wickets = innings.getTotalWickets();

        current.legalBalls = innings.getLegalBalls();

        current.extras = innings.getExtras();

        current.inningsComplete =

                "COMPLETED".equals(innings.getStatus());

        current.message = ball.getCommentary();

        if (current.inningsComplete) {

            return;
        }

        String extra = ball.getExtraType();

        // Handle free hit.

        if ("NO_BALL".equals(extra)) {

            current.freeHit = true;

            return;
        }

        if ("WIDE".equals(extra)) {

            return;
        }

        current.freeHit = false;

        // Replace dismissed batsman.

        if (ball.isWicket()) {

            current.striker =
                    current.nextBatter++;

            // Rotate strike after odd runs.

        } else if (

                (ball.getRuns() +
                        ball.getExtraRuns()) % 2 != 0

        ) {

            swapStrike(current);
        }

        // Rotate strike after every completed over.

        if (current.legalBalls % 6 == 0) {

            swapStrike(current);
        }
    }

    // ==========================================
    // SWAP STRIKER AND NON-STRIKER
    // ==========================================

    private void swapStrike(Job current) {

        int temp = current.striker;

        current.striker = current.nonStriker;

        current.nonStriker = temp;
    }

    // ==========================================
    // ERROR RESPONSES
    // ==========================================

    private ResponseStatusException badRequest(
            String message) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message);
    }

    private ResponseStatusException conflict(
            String message) {

        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                message);
    }

    // ==========================================
    // SHUT DOWN SIMULATION THREAD
    // ==========================================

    @PreDestroy
    public synchronized void shutdown() {

        cancel();

        executor.shutdownNow();
    }
}