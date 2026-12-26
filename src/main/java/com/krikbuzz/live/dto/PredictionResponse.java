
package com.krikbuzz.live.dto;

import com.krikbuzz.live.entity.Prediction;
import com.krikbuzz.live.entity.PredictionBucket;
import com.krikbuzz.live.entity.PredictionStatus;

import java.time.LocalDateTime;

public class PredictionResponse {

    private Long id;
    private Long matchId;
    private Long inningsId;
    private int inningsNumber;
    private int overNumber;

    private PredictionBucket bucket;
    private Integer actualRuns;
    private PredictionBucket actualBucket;

    private int points;
    private PredictionStatus status;

    private LocalDateTime createdAt;
    private LocalDateTime evaluatedAt;

    public PredictionResponse() {
    }

    public PredictionResponse(Prediction prediction) {

        this.id = prediction.getId();

        this.matchId =
                prediction.getMatch().getId();

        this.inningsId =
                prediction.getInnings().getId();

        this.inningsNumber =
                prediction.getInnings().getInningsNumber();

        this.overNumber =
                prediction.getOverNumber();

        this.bucket = prediction.getBucket();

        this.actualRuns =
                prediction.getActualRuns();

        this.actualBucket =
                prediction.getActualBucket();

        this.points = prediction.getPoints();

        this.status = prediction.getStatus();

        this.createdAt =
                prediction.getCreatedAt();

        this.evaluatedAt =
                prediction.getEvaluatedAt();
    }

    public Long getId() {
        return id;
    }

    public Long getMatchId() {
        return matchId;
    }

    public Long getInningsId() {
        return inningsId;
    }

    public int getInningsNumber() {
        return inningsNumber;
    }

    public int getOverNumber() {
        return overNumber;
    }

    public PredictionBucket getBucket() {
        return bucket;
    }

    public Integer getActualRuns() {
        return actualRuns;
    }

    public PredictionBucket getActualBucket() {
        return actualBucket;
    }

    public int getPoints() {
        return points;
    }

    public PredictionStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getEvaluatedAt() {
        return evaluatedAt;
    }
}

