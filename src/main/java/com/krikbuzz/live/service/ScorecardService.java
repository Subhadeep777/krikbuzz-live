
package com.krikbuzz.live.service;

import com.krikbuzz.live.dto.BattingScoreDTO;
import com.krikbuzz.live.dto.BowlingScoreDTO;
import com.krikbuzz.live.dto.ScorecardDTO;

import com.krikbuzz.live.entity.Ball;
import com.krikbuzz.live.entity.Innings;
import com.krikbuzz.live.entity.Player;

import com.krikbuzz.live.repository.BallRepository;
import com.krikbuzz.live.repository.InningsRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class ScorecardService {

    private final BallRepository ballRepository;
    private final InningsRepository inningsRepository;

    public ScorecardService(
            BallRepository ballRepository,
            InningsRepository inningsRepository) {

        this.ballRepository = ballRepository;
        this.inningsRepository = inningsRepository;
    }

    // Generate scorecard for a particular innings
    @Transactional(readOnly = true)
    public ScorecardDTO getInningsScorecard(Long inningsId) {

        Innings innings = inningsRepository
                .findById(inningsId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Innings not found"));

        List<Ball> balls = ballRepository
                .findByInningsIdOrderByIdAsc(inningsId);

        Map<Long, BattingScoreDTO> battingMap =
                new LinkedHashMap<>();

        Map<Long, BowlingScoreDTO> bowlingMap =
                new LinkedHashMap<>();

        Map<Integer, Integer> overLegalBalls =
                new HashMap<>();

        Map<Integer, Integer> overRuns =
                new HashMap<>();

        Map<Integer, Long> overBowler =
                new HashMap<>();

        Map<Integer, Boolean> mixedBowlerOver =
                new HashMap<>();

        // Process every delivery
        for (Ball ball : balls) {

            Player batsman = ball.getBatsman();
            Player bowler = ball.getBowler();

            Long batsmanId = batsman.getId();
            Long bowlerId = bowler.getId();

            BattingScoreDTO batting = battingMap
                    .computeIfAbsent(
                            batsmanId,
                            id -> new BattingScoreDTO(
                                    id, batsman.getName()));

            BowlingScoreDTO bowling = bowlingMap
                    .computeIfAbsent(
                            bowlerId,
                            id -> new BowlingScoreDTO(
                                    id, bowler.getName()));

            String extraType = ball.getExtraType();

            if (extraType == null) {
                extraType = "NONE";
            }

            extraType = extraType.trim()
                    .toUpperCase(Locale.ROOT);

            boolean wide = "WIDE".equals(extraType);

            boolean noBall = "NO_BALL".equals(extraType);

            boolean legalDelivery = !wide && !noBall;

            // -------------------------
            // BATTING STATISTICS
            // -------------------------

            batting.setRuns(
                    batting.getRuns() + ball.getRuns());

            // Wides are not counted as balls faced
            if (!wide) {

                batting.setBalls(
                        batting.getBalls() + 1);
            }

            // Count boundaries
            if (ball.getRuns() == 4) {

                batting.setFours(
                        batting.getFours() + 1);
            }

            if (ball.getRuns() == 6) {

                batting.setSixes(
                        batting.getSixes() + 1);
            }

            // -------------------------
            // BOWLING STATISTICS
            // -------------------------

            if (legalDelivery) {

                bowling.setLegalBalls(
                        bowling.getLegalBalls() + 1);
            }

            int concededRuns = ball.getRuns();

            // Wides and no-balls are charged
            // to the bowler
            if (wide || noBall) {

                concededRuns += ball.getExtraRuns();
            }

            // Byes and leg-byes are not charged
            // to the bowler
            bowling.setRuns(
                    bowling.getRuns() + concededRuns);

            if (wide) {

                bowling.setWides(
                        bowling.getWides() + 1);
            }

            if (noBall) {

                bowling.setNoBalls(
                        bowling.getNoBalls() + 1);
            }

            // -------------------------
            // WICKET STATISTICS
            // -------------------------

            if (ball.isWicket()) {

                String wicketType = ball.getWicketType();

                if (wicketType == null ||
                        wicketType.isBlank()) {

                    wicketType = "UNKNOWN";
                }

                wicketType = wicketType.trim()
                        .toUpperCase(Locale.ROOT)
                        .replace(' ', '_')
                        .replace('-', '_');

                batting.setOut(true);

                batting.setDismissal(
                        wicketType.replace('_', ' ')
                                .toLowerCase(Locale.ROOT));

                // Only bowler-creditable dismissals
                if (List.of(
                        "BOWLED",
                        "CAUGHT",
                        "LBW",
                        "STUMPED",
                        "HIT_WICKET",
                        "CAUGHT_AND_BOWLED"
                ).contains(wicketType)) {

                    bowling.setWickets(
                            bowling.getWickets() + 1);
                }
            }

            // -------------------------
            // MAIDEN OVER CALCULATION
            // -------------------------

            int overNumber = ball.getOverNumber();

            Long previousBowler = overBowler
                    .putIfAbsent(overNumber, bowlerId);

            if (previousBowler != null &&
                    !previousBowler.equals(bowlerId)) {

                mixedBowlerOver.put(overNumber, true);
            }

            overRuns.merge(
                    overNumber,
                    concededRuns,
                    Integer::sum);

            if (legalDelivery) {

                overLegalBalls.merge(
                        overNumber,
                        1,
                        Integer::sum);
            }
        }

        // Count completed maiden overs
        for (Map.Entry<Integer, Integer> entry :
                overLegalBalls.entrySet()) {

            int overNumber = entry.getKey();

            int legalBalls = entry.getValue();

            int runs = overRuns
                    .getOrDefault(overNumber, 0);

            boolean mixed = mixedBowlerOver
                    .getOrDefault(overNumber, false);

            if (legalBalls == 6 &&
                    runs == 0 && !mixed) {

                Long bowlerId =
                        overBowler.get(overNumber);

                BowlingScoreDTO bowling =
                        bowlingMap.get(bowlerId);

                if (bowling != null) {

                    bowling.setMaidens(
                            bowling.getMaidens() + 1);
                }
            }
        }

        // -------------------------
        // BUILD FINAL SCORECARD
        // -------------------------

        ScorecardDTO scorecard = new ScorecardDTO();

        scorecard.setMatchId(
                innings.getMatch().getId());

        scorecard.setInningsId(
                innings.getId());

        scorecard.setInningsNumber(
                innings.getInningsNumber());

        scorecard.setBattingTeam(
                innings.getBattingTeam().getName());

        scorecard.setBowlingTeam(
                innings.getBowlingTeam().getName());

        scorecard.setTotalRuns(
                innings.getTotalRuns());

        scorecard.setTotalWickets(
                innings.getTotalWickets());

        scorecard.setExtras(
                innings.getExtras());

        scorecard.setLegalBalls(
                innings.getLegalBalls());

        scorecard.setStatus(
                innings.getStatus());

        scorecard.setBatting(
                new ArrayList<>(battingMap.values()));

        scorecard.setBowling(
                new ArrayList<>(bowlingMap.values()));

        return scorecard;
    }

    // Generate scorecards for all innings of a match
    @Transactional(readOnly = true)
    public List<ScorecardDTO> getMatchScorecard(
            Long matchId) {

        List<Innings> inningsList =
                inningsRepository.findByMatchId(matchId);

        List<ScorecardDTO> scorecards =
                new ArrayList<>();

        inningsList.sort(
                Comparator.comparingInt(
                        Innings::getInningsNumber));

        for (Innings innings : inningsList) {

            scorecards.add(
                    getInningsScorecard(innings.getId()));
        }

        return scorecards;
    }
}
