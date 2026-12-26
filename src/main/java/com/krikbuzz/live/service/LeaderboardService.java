
package com.krikbuzz.live.service;

import com.krikbuzz.live.dto.LeaderboardDTO;

import com.krikbuzz.live.entity.Prediction;
import com.krikbuzz.live.entity.PredictionStatus;
import com.krikbuzz.live.entity.User;

import com.krikbuzz.live.repository.MatchRepository;
import com.krikbuzz.live.repository.PredictionRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class LeaderboardService {

    private final PredictionRepository predictionRepository;
    private final MatchRepository matchRepository;

    public LeaderboardService(
            PredictionRepository predictionRepository,
            MatchRepository matchRepository) {

        this.predictionRepository = predictionRepository;
        this.matchRepository = matchRepository;
    }

    // ==========================================
    // GET MATCH LEADERBOARD
    // ==========================================

    @Transactional(readOnly = true)
    public List<LeaderboardDTO> getMatchLeaderboard(
            Long matchId) {

        // Validate match existence

        if (!matchRepository.existsById(matchId)) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Match not found"
            );
        }

        // Fetch evaluated predictions only

        List<Prediction> predictions =
                predictionRepository.findByMatchIdAndStatus(
                        matchId,
                        PredictionStatus.EVALUATED
                );

        // Return empty leaderboard if no predictions
        // have been evaluated

        if (predictions.isEmpty()) {

            return List.of();
        }

        // ==========================================
        // GROUP PREDICTIONS BY USER
        // ==========================================

        Map<Long, LeaderboardDTO> leaderboardMap =
                new HashMap<>();

        for (Prediction prediction : predictions) {

            User user = prediction.getUser();

            Long userId = user.getId();

            // Create leaderboard entry if absent

            LeaderboardDTO entry =
                    leaderboardMap.computeIfAbsent(
                            userId,
                            id -> new LeaderboardDTO(
                                    0,
                                    userId,
                                    user.getName(),
                                    0L,
                                    0,
                                    0
                            )
                    );

            // Add prediction points

            entry.setPoints(
                    entry.getPoints()
                            + prediction.getPoints()
            );

            // Increment total evaluated predictions

            entry.setTotalPredictions(
                    entry.getTotalPredictions() + 1
            );

            // Exact prediction earns 10 points

            if (prediction.getPoints() == 10) {

                entry.setCorrectPredictions(
                        entry.getCorrectPredictions() + 1
                );
            }
        }

        // ==========================================
        // CONVERT MAP TO LIST
        // ==========================================

        List<LeaderboardDTO> leaderboard =
                new ArrayList<>(
                        leaderboardMap.values()
                );

        // ==========================================
        // SORT LEADERBOARD
        // ==========================================

        // Priority 1: Highest total points
        // Priority 2: Highest correct predictions
        // Priority 3: Lowest user ID

        leaderboard.sort(

                Comparator
                        .comparingLong(
                                LeaderboardDTO::getPoints
                        )
                        .reversed()

                        .thenComparing(
                                Comparator.comparingInt(
                                        LeaderboardDTO::getCorrectPredictions
                                ).reversed()
                        )

                        .thenComparing(
                                LeaderboardDTO::getUserId
                        )
        );

        // ==========================================
        // ASSIGN RANKS
        // ==========================================

        for (int i = 0; i < leaderboard.size(); i++) {

            leaderboard.get(i).setRank(i + 1);
        }

        return leaderboard;
    }
}

