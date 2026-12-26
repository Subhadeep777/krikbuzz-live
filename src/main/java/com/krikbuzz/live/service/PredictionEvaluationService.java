
package com.krikbuzz.live.service;

import com.krikbuzz.live.entity.Ball;
import com.krikbuzz.live.entity.Innings;
import com.krikbuzz.live.entity.Prediction;
import com.krikbuzz.live.entity.PredictionBucket;
import com.krikbuzz.live.entity.PredictionStatus;

import com.krikbuzz.live.repository.BallRepository;
import com.krikbuzz.live.repository.PredictionRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class PredictionEvaluationService {

    private final PredictionRepository predictionRepository;
    private final BallRepository ballRepository;

    public PredictionEvaluationService(
            PredictionRepository predictionRepository,
            BallRepository ballRepository) {

        this.predictionRepository = predictionRepository;
        this.ballRepository = ballRepository;
    }

    // ==========================================
    // PROCESS DELIVERY
    // ==========================================

    @Transactional(propagation = Propagation.MANDATORY)
    public void processDelivery(
            Innings innings,
            Ball ball) {

        String extraType = ball.getExtraType();

        boolean legalDelivery =
                !"WIDE".equalsIgnoreCase(extraType) &&
                        !"NO_BALL".equalsIgnoreCase(extraType);

        int legalBalls = innings.getLegalBalls();

        // Evaluate only after six legal deliveries

        boolean overCompleted =
                legalDelivery &&
                        legalBalls > 0 &&
                        legalBalls % 6 == 0;

        if (overCompleted) {

            int completedOver = legalBalls / 6;

            evaluateCompletedOver(
                    innings.getId(),
                    completedOver
            );
        }

        // Cancel remaining predictions if innings ends

        if ("COMPLETED".equals(innings.getStatus())) {

            cancelPendingPredictions(
                    innings.getId()
            );
        }
    }

    // ==========================================
    // EVALUATE COMPLETED OVER
    // ==========================================

    @Transactional(propagation = Propagation.MANDATORY)
    public void evaluateCompletedOver(
            Long inningsId,
            int overNumber) {

        if (overNumber < 1) {
            throw new IllegalArgumentException(
                    "Invalid over number"
            );
        }

        List<Prediction> predictions =
                predictionRepository
                        .findByInningsIdAndOverNumberAndStatus(
                                inningsId,
                                overNumber,
                                PredictionStatus.PENDING
                        );

        if (predictions.isEmpty()) {
            return;
        }

        // Convert one-based prediction over
        // to zero-based ball over

        int ballOverNumber = overNumber - 1;

        List<Ball> deliveries =
                ballRepository
                        .findByInningsIdAndOverNumberOrderByIdAsc(
                                inningsId,
                                ballOverNumber
                        );

        int legalDeliveries = 0;
        int actualRuns = 0;

        for (Ball ball : deliveries) {

            actualRuns += ball.getRuns()
                    + ball.getExtraRuns();

            String extraType = ball.getExtraType();

            boolean legalDelivery =
                    !"WIDE".equalsIgnoreCase(extraType) &&
                            !"NO_BALL".equalsIgnoreCase(extraType);

            if (legalDelivery) {
                legalDeliveries++;
            }
        }

        // Do not evaluate incomplete overs

        if (legalDeliveries != 6) {
            return;
        }

        PredictionBucket actualBucket =
                determineBucket(actualRuns);

        LocalDateTime evaluatedAt =
                LocalDateTime.now();

        for (Prediction prediction : predictions) {

            int points = calculatePoints(
                    prediction.getBucket(),
                    actualBucket
            );

            prediction.setActualRuns(actualRuns);
            prediction.setActualBucket(actualBucket);
            prediction.setPoints(points);

            prediction.setStatus(
                    PredictionStatus.EVALUATED
            );

            prediction.setEvaluatedAt(evaluatedAt);
        }

        predictionRepository.saveAll(predictions);
    }

    // ==========================================
    // DETERMINE ACTUAL BUCKET
    // ==========================================

    private PredictionBucket determineBucket(
            int actualRuns) {

        if (actualRuns <= 5) {

            return PredictionBucket.LOW;
        }

        if (actualRuns <= 10) {

            return PredictionBucket.MEDIUM;
        }

        return PredictionBucket.HIGH;
    }

    // ==========================================
    // CALCULATE POINTS
    // ==========================================

    private int calculatePoints(
            PredictionBucket predicted,
            PredictionBucket actual) {

        if (predicted == actual) {

            return 10;
        }

        int difference = Math.abs(
                predicted.ordinal() -
                        actual.ordinal()
        );

        if (difference == 1) {

            return 3;
        }

        return 0;
    }

    // ==========================================
    // CANCEL UNFINISHED PREDICTIONS
    // ==========================================

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelPendingPredictions(
            Long inningsId) {

        List<Prediction> predictions =
                predictionRepository
                        .findByInningsIdAndStatus(
                                inningsId,
                                PredictionStatus.PENDING
                        );

        if (predictions.isEmpty()) {
            return;
        }

        LocalDateTime evaluatedAt =
                LocalDateTime.now();

        for (Prediction prediction : predictions) {

            prediction.setStatus(
                    PredictionStatus.CANCELLED
            );

            prediction.setPoints(0);
            prediction.setEvaluatedAt(evaluatedAt);
        }

        predictionRepository.saveAll(predictions);
    }
}

