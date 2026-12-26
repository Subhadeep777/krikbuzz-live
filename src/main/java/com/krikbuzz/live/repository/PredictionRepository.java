
package com.krikbuzz.live.repository;

import com.krikbuzz.live.entity.Prediction;
import com.krikbuzz.live.entity.PredictionStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PredictionRepository
        extends JpaRepository<Prediction, Long> {

    // Check duplicate prediction
    boolean existsByUserIdAndInningsIdAndOverNumber(
            Long userId,
            Long inningsId,
            int overNumber
    );

    // Find a user's prediction for a specific over
    Optional<Prediction>
    findByUserIdAndInningsIdAndOverNumber(
            Long userId,
            Long inningsId,
            int overNumber
    );

    // Find predictions belonging to a match
    List<Prediction> findByMatchId(Long matchId);

    // Find all predictions submitted by a user
    List<Prediction> findByUserId(Long userId);

    // Find a user's predictions for a particular match
    List<Prediction>
    findByUserIdAndMatchIdOrderByIdDesc(
            Long userId,
            Long matchId
    );

    // Find pending predictions for over evaluation
    List<Prediction>
    findByInningsIdAndOverNumberAndStatus(
            Long inningsId,
            int overNumber,
            PredictionStatus status
    );

    // Find pending predictions when innings ends
    List<Prediction> findByInningsIdAndStatus(
            Long inningsId,
            PredictionStatus status
    );

    // Find predictions for leaderboard calculation
    List<Prediction> findByMatchIdAndStatus(
            Long matchId,
            PredictionStatus status
    );

    // Count predictions for a particular match
    long countByMatchId(Long matchId);
}

