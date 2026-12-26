
package com.krikbuzz.live.service;

import com.krikbuzz.live.entity.Innings;
import com.krikbuzz.live.entity.Match;
import com.krikbuzz.live.entity.Team;

import com.krikbuzz.live.repository.InningsRepository;
import com.krikbuzz.live.repository.MatchRepository;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import java.util.List;
import java.util.Optional;

@Service
public class InningsService {

    private final InningsRepository inningsRepository;
    private final MatchRepository matchRepository;

    private final PredictionEvaluationService
            predictionEvaluationService;

    public InningsService(
            InningsRepository inningsRepository,
            MatchRepository matchRepository,
            PredictionEvaluationService predictionEvaluationService) {

        this.inningsRepository = inningsRepository;
        this.matchRepository = matchRepository;

        this.predictionEvaluationService =
                predictionEvaluationService;
    }

    // ==========================================
    // CREATE INNINGS
    // ==========================================

    @Transactional
    public Innings saveInnings(Innings innings) {

        if (innings.getMatch() == null ||
                innings.getMatch().getId() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Match ID is required");
        }

        Long matchId = innings.getMatch().getId();

        Match match = matchRepository.findById(matchId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Match not found"));

        // Match must be live

        if (!"LIVE".equals(match.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Match must be LIVE to start innings");
        }

        // Validate batting and bowling teams

        if (innings.getBattingTeam() == null ||
                innings.getBowlingTeam() == null ||
                innings.getBattingTeam().getId() == null ||
                innings.getBowlingTeam().getId() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Batting and bowling team IDs are required");
        }

        Long battingId =
                innings.getBattingTeam().getId();

        Long bowlingId =
                innings.getBowlingTeam().getId();

        if (battingId.equals(bowlingId)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Batting and bowling teams cannot be the same");
        }

        Team team1 = match.getTeam1();
        Team team2 = match.getTeam2();

        boolean validTeams =
                (battingId.equals(team1.getId()) &&
                        bowlingId.equals(team2.getId())) ||
                        (battingId.equals(team2.getId()) &&
                                bowlingId.equals(team1.getId()));

        if (!validTeams) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Teams must belong to this match");
        }

        // Determine maximum innings

        boolean isTest = "TEST".equalsIgnoreCase(
                match.getMatchFormat());

        int maxInnings = isTest ? 4 : 2;

        int inningsNumber = innings.getInningsNumber();

        if (inningsNumber < 1 ||
                inningsNumber > maxInnings) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid innings number");
        }

        // Prevent duplicate innings

        if (inningsRepository.existsByMatchIdAndInningsNumber(
                matchId, inningsNumber)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Innings already exists");
        }

        // ==========================================
        // VALIDATE FIRST INNINGS AGAINST TOSS
        // ==========================================

        if (inningsNumber == 1) {

            if (match.getTossWinner() == null ||
                    match.getTossDecision() == null) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Toss must be recorded first");
            }

            Long tossWinnerId =
                    match.getTossWinner().getId();

            if ("BAT".equals(match.getTossDecision()) &&
                    !battingId.equals(tossWinnerId)) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Toss winner must bat first");
            }

            if ("BOWL".equals(match.getTossDecision()) &&
                    !bowlingId.equals(tossWinnerId)) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Toss winner must bowl first");
            }
        }

        // ==========================================
        // VALIDATE PREVIOUS INNINGS
        // ==========================================

        if (inningsNumber > 1) {

            Innings previousInnings = inningsRepository
                    .findByMatchIdAndInningsNumber(
                            matchId,
                            inningsNumber - 1)
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST,
                                    "Previous innings not found"));

            if (!"COMPLETED".equals(
                    previousInnings.getStatus())) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Previous innings must be completed");
            }

            // Teams must switch in limited-overs cricket

            if (!isTest && inningsNumber == 2) {

                if (!battingId.equals(
                        previousInnings.getBowlingTeam().getId()) ||
                        !bowlingId.equals(
                                previousInnings.getBattingTeam().getId())) {

                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Batting and bowling teams must switch");
                }
            }
        }

        // ==========================================
        // INITIALIZE NEW INNINGS
        // ==========================================

        innings.setId(null);
        innings.setMatch(match);

        innings.setBattingTeam(
                battingId.equals(team1.getId())
                        ? team1 : team2);

        innings.setBowlingTeam(
                bowlingId.equals(team1.getId())
                        ? team1 : team2);

        innings.setTotalRuns(0);
        innings.setTotalWickets(0);
        innings.setLegalBalls(0);
        innings.setExtras(0);

        innings.setStatus("IN_PROGRESS");

        return inningsRepository.save(innings);
    }

    // ==========================================
    // GET ALL INNINGS
    // ==========================================

    public List<Innings> getAllInnings() {

        return inningsRepository.findAll();
    }

    // ==========================================
    // GET INNINGS BY ID
    // ==========================================

    public Optional<Innings> getInningsById(Long id) {

        return inningsRepository.findById(id);
    }

    // ==========================================
    // GET INNINGS BY MATCH ID
    // ==========================================

    public List<Innings> getInningsByMatchId(
            Long matchId) {

        return inningsRepository.findByMatchId(matchId);
    }

    // ==========================================
    // GET INNINGS BY MATCH AND NUMBER
    // ==========================================

    public Optional<Innings> getInningsByMatchAndNumber(
            Long matchId,
            int inningsNumber) {

        return inningsRepository
                .findByMatchIdAndInningsNumber(
                        matchId,
                        inningsNumber);
    }

    // ==========================================
    // GET INNINGS BY STATUS
    // ==========================================

    public List<Innings> getInningsByStatus(
            String status) {

        return inningsRepository.findByStatus(status);
    }

    // ==========================================
    // MANUALLY COMPLETE INNINGS
    // ==========================================

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Innings completeInnings(Long id) {

        // Acquire database row lock

        Innings innings = inningsRepository
                .findByIdForUpdate(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Innings not found"));

        // Validate innings status

        if (!"IN_PROGRESS".equals(innings.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only in-progress innings can be completed");
        }

        // Validate match status

        if (!"LIVE".equals(
                innings.getMatch().getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Match must be LIVE");
        }

        // Mark innings as completed

        innings.setStatus("COMPLETED");

        Innings completedInnings =
                inningsRepository.save(innings);

        // ==========================================
        // CANCEL UNFINISHED FAN PREDICTIONS
        // ==========================================

        predictionEvaluationService
                .cancelPendingPredictions(
                        completedInnings.getId()
                );

        return completedInnings;
    }
}
