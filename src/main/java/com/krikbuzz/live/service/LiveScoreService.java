
package com.krikbuzz.live.service;

import com.krikbuzz.live.dto.LiveScoreDTO;
import com.krikbuzz.live.dto.RecentBallDTO;
import com.krikbuzz.live.dto.ScorecardDTO;

import com.krikbuzz.live.entity.Ball;
import com.krikbuzz.live.entity.Innings;
import com.krikbuzz.live.entity.Match;

import com.krikbuzz.live.repository.BallRepository;
import com.krikbuzz.live.repository.InningsRepository;
import com.krikbuzz.live.repository.MatchRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class LiveScoreService {

    private final MatchRepository matchRepository;
    private final InningsRepository inningsRepository;
    private final BallRepository ballRepository;
    private final ScorecardService scorecardService;

    public LiveScoreService(
            MatchRepository matchRepository,
            InningsRepository inningsRepository,
            BallRepository ballRepository,
            ScorecardService scorecardService) {

        this.matchRepository = matchRepository;
        this.inningsRepository = inningsRepository;
        this.ballRepository = ballRepository;
        this.scorecardService = scorecardService;
    }

    // Get complete live score
    @Transactional(readOnly = true)
    public LiveScoreDTO getLiveScore(Long matchId) {

        Match match = matchRepository.findById(matchId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Match not found"
                        ));

        LiveScoreDTO dto = new LiveScoreDTO();

        // Basic match details
        dto.setMatchId(match.getId());

        dto.setTeam1(match.getTeam1().getName());
        dto.setTeam2(match.getTeam2().getName());

        dto.setTeam1ShortName(
                match.getTeam1().getShortName());

        dto.setTeam2ShortName(
                match.getTeam2().getShortName());

        dto.setMatchFormat(match.getMatchFormat());
        dto.setVenue(match.getVenue());
        dto.setMatchDate(match.getMatchDate());
        dto.setStatus(match.getStatus());

        // Toss details
        if (match.getTossWinner() != null) {

            dto.setTossWinner(
                    match.getTossWinner().getName());
        }

        dto.setTossDecision(match.getTossDecision());

        // Winner details
        if (match.getWinner() != null) {

            dto.setWinner(
                    match.getWinner().getName());
        }

        dto.setOvers("0.0");
        dto.setCurrentRunRate(0.0);

        // Fetch all innings
        List<Innings> inningsList = new ArrayList<>(
                inningsRepository.findByMatchId(matchId));

        inningsList.sort(
                Comparator.comparingInt(
                        Innings::getInningsNumber));

        // Match has not started
        if (inningsList.isEmpty()) {

            if ("UPCOMING".equalsIgnoreCase(
                    match.getStatus())) {

                dto.setResult("Match yet to start");

            } else {

                dto.setResult("Waiting for innings");
            }

            return dto;
        }

        // Generate innings scorecards
        List<ScorecardDTO> scorecards =
                new ArrayList<>();

        for (Innings innings : inningsList) {

            ScorecardDTO scorecard =
                    scorecardService.getInningsScorecard(
                            innings.getId());

            scorecards.add(scorecard);
        }

        dto.setInnings(scorecards);

        // Find current innings
        Innings currentInnings = inningsList.stream()
                .filter(innings ->
                        "IN_PROGRESS".equalsIgnoreCase(
                                innings.getStatus())
                                || "LIVE".equalsIgnoreCase(
                                innings.getStatus()))
                .reduce((first, second) -> second)
                .orElse(inningsList.get(
                        inningsList.size() - 1));

        dto.setCurrentInningsId(
                currentInnings.getId());

        dto.setCurrentInningsNumber(
                currentInnings.getInningsNumber());

        dto.setBattingTeam(
                currentInnings.getBattingTeam().getName());

        dto.setBowlingTeam(
                currentInnings.getBowlingTeam().getName());

        dto.setTotalRuns(
                currentInnings.getTotalRuns());

        dto.setTotalWickets(
                currentInnings.getTotalWickets());

        dto.setLegalBalls(
                currentInnings.getLegalBalls());

        dto.setExtras(
                currentInnings.getExtras());

        dto.setOvers(
                calculateOvers(
                        currentInnings.getLegalBalls()));

        dto.setCurrentRunRate(
                calculateRunRate(
                        currentInnings.getTotalRuns(),
                        currentInnings.getLegalBalls()));

        // Current batting and bowling scorecard
        for (ScorecardDTO scorecard : scorecards) {

            if (currentInnings.getId().equals(
                    scorecard.getInningsId())) {

                dto.setBatting(scorecard.getBatting());
                dto.setBowling(scorecard.getBowling());

                break;
            }
        }

        // Fetch ball-by-ball information
        List<Ball> balls =
                ballRepository.findByInningsIdOrderByIdAsc(
                        currentInnings.getId());

        // Latest commentary
        if (!balls.isEmpty()) {

            Ball latestBall =
                    balls.get(balls.size() - 1);

            dto.setLatestCommentary(
                    latestBall.getCommentary());
        }

        // Recent six deliveries
        dto.setRecentBalls(getRecentBalls(balls));

        // Calculate target and required run rate
        calculateChase(
                dto,
                match,
                currentInnings,
                inningsList);

        // Calculate match result
        dto.setResult(
                calculateResult(
                        match,
                        currentInnings,
                        inningsList,
                        dto));

        return dto;
    }

    // Get all currently live matches
    @Transactional(readOnly = true)
    public List<LiveScoreDTO> getAllLiveMatches() {

        List<LiveScoreDTO> result =
                new ArrayList<>();

        for (Match match : matchRepository.findAll()) {

            if ("LIVE".equalsIgnoreCase(
                    match.getStatus())) {

                result.add(
                        getLiveScore(match.getId()));
            }
        }

        return result;
    }

    // Get all match scores
    @Transactional(readOnly = true)
    public List<LiveScoreDTO> getAllMatchScores() {

        List<LiveScoreDTO> result =
                new ArrayList<>();

        for (Match match : matchRepository.findAll()) {

            result.add(
                    getLiveScore(match.getId()));
        }

        return result;
    }

    // Get last six delivery records
    private List<RecentBallDTO> getRecentBalls(
            List<Ball> balls) {

        List<RecentBallDTO> recentBalls =
                new ArrayList<>();

        int start = Math.max(0, balls.size() - 6);

        for (int i = start; i < balls.size(); i++) {

            Ball ball = balls.get(i);

            RecentBallDTO dto =
                    new RecentBallDTO();

            dto.setBallId(ball.getId());

            dto.setOverNumber(ball.getOverNumber());
            dto.setBallNumber(ball.getBallNumber());

            if (ball.getBatsman() != null) {

                dto.setBatsman(
                        ball.getBatsman().getName());
            }

            if (ball.getBowler() != null) {

                dto.setBowler(
                        ball.getBowler().getName());
            }

            dto.setRuns(ball.getRuns());
            dto.setExtraRuns(ball.getExtraRuns());
            dto.setExtraType(ball.getExtraType());

            dto.setWicket(ball.isWicket());
            dto.setWicketType(ball.getWicketType());

            dto.setCommentary(ball.getCommentary());

            dto.setDisplay(getBallDisplay(ball));

            recentBalls.add(dto);
        }

        return recentBalls;
    }

    // Generate delivery display symbols
    private String getBallDisplay(Ball ball) {

        String extraType = ball.getExtraType() == null
                ? "NONE"
                : ball.getExtraType()
                .toUpperCase(Locale.ROOT);

        String display;

        switch (extraType) {

            case "WIDE":

                display = ball.getExtraRuns() == 1
                        ? "Wd"
                        : ball.getExtraRuns() + "Wd";

                break;

            case "NO_BALL":
            case "NOBALL":

                int total = ball.getRuns()
                        + ball.getExtraRuns();

                display = total == 1
                        ? "Nb"
                        : total + "Nb";

                break;

            case "BYE":

                display = ball.getExtraRuns() + "B";

                break;

            case "LEG_BYE":
            case "LEGBYE":

                display = ball.getExtraRuns() + "Lb";

                break;

            default:

                display = String.valueOf(
                        ball.getRuns());
        }

        if (ball.isWicket()) {

            return "0".equals(display)
                    ? "W"
                    : display + "+W";
        }

        return display;
    }

    // Calculate chase information
    private void calculateChase(
            LiveScoreDTO dto,
            Match match,
            Innings currentInnings,
            List<Innings> inningsList) {

        int maximumBalls =
                getMaximumBalls(match.getMatchFormat());

        if (maximumBalls == 0) {
            return;
        }

        int ballsRemaining = Math.max(
                0,
                maximumBalls
                        - currentInnings.getLegalBalls());

        dto.setBallsRemaining(ballsRemaining);

        // Target applies to second innings
        if (currentInnings.getInningsNumber() != 2) {
            return;
        }

        Innings firstInnings = inningsList.stream()
                .filter(innings ->
                        innings.getInningsNumber() == 1)
                .findFirst()
                .orElse(null);

        if (firstInnings == null) {
            return;
        }

        int target =
                firstInnings.getTotalRuns() + 1;

        int runsRequired = Math.max(
                0,
                target - currentInnings.getTotalRuns());

        dto.setTarget(target);
        dto.setRunsRequired(runsRequired);

        // Required run rate
        if (runsRequired == 0) {

            dto.setRequiredRunRate(0.0);

        } else if (ballsRemaining > 0
                && "LIVE".equalsIgnoreCase(
                match.getStatus())
                && !"COMPLETED".equalsIgnoreCase(
                currentInnings.getStatus())) {

            double requiredRunRate =
                    runsRequired * 6.0 / ballsRemaining;

            dto.setRequiredRunRate(
                    round(requiredRunRate));

        } else {

            dto.setRequiredRunRate(null);
        }
    }

    // Calculate match result
    private String calculateResult(
            Match match,
            Innings currentInnings,
            List<Innings> inningsList,
            LiveScoreDTO dto) {

        String status = match.getStatus();

        if ("COMPLETED".equalsIgnoreCase(status)) {

            if (match.getWinner() == null) {

                if (getMaximumBalls(
                        match.getMatchFormat()) > 0
                        && inningsList.size() == 2
                        && inningsList.get(0).getTotalRuns()
                        == inningsList.get(1).getTotalRuns()) {

                    return "Match tied";
                }

                return "Match completed";
            }

            String winnerName =
                    match.getWinner().getName();

            if (getMaximumBalls(
                    match.getMatchFormat()) > 0
                    && inningsList.size() >= 2) {

                Innings first = inningsList.get(0);
                Innings second = inningsList.get(1);

                // Chasing team wins
                if (match.getWinner().getId().equals(
                        second.getBattingTeam().getId())) {

                    int wicketsRemaining =
                            10 - second.getTotalWickets();

                    return winnerName + " won by "
                            + wicketsRemaining
                            + (wicketsRemaining == 1
                            ? " wicket" : " wickets");
                }

                // Defending team wins
                int margin = first.getTotalRuns()
                        - second.getTotalRuns();

                if (margin > 0) {

                    return winnerName + " won by "
                            + margin
                            + (margin == 1
                            ? " run" : " runs");
                }
            }

            return winnerName + " won the match";
        }

        if ("UPCOMING".equalsIgnoreCase(status)) {

            return "Match yet to start";
        }

        if ("LIVE".equalsIgnoreCase(status)) {

            if ("COMPLETED".equalsIgnoreCase(
                    currentInnings.getStatus())) {

                return "Innings completed";
            }

            if (dto.getTarget() != null) {

                return dto.getBattingTeam()
                        + " need "
                        + dto.getRunsRequired()
                        + " runs from "
                        + dto.getBallsRemaining()
                        + " balls";
            }

            return "Match in progress";
        }

        return status;
    }

    // Maximum legal balls according to format
    private int getMaximumBalls(String format) {

        if (format == null) {
            return 0;
        }

        switch (format.toUpperCase(Locale.ROOT)) {

            case "T20":
            case "T20I":
                return 120;

            case "ODI":
                return 300;

            case "T10":
                return 60;

            default:
                return 0;
        }
    }

    // Convert legal balls into cricket overs
    private String calculateOvers(int legalBalls) {

        return (legalBalls / 6)
                + "."
                + (legalBalls % 6);
    }

    // Calculate current run rate
    private double calculateRunRate(
            int runs,
            int legalBalls) {

        if (legalBalls == 0) {
            return 0.0;
        }

        return round(runs * 6.0 / legalBalls);
    }

    // Round decimal values
    private double round(double value) {

        return Math.round(value * 100.0) / 100.0;
    }
}

