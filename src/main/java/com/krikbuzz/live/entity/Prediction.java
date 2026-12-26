
package com.krikbuzz.live.entity;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "predictions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_user_innings_over",
                        columnNames = {
                                "user_id",
                                "innings_id",
                                "over_number"
                        }
                )
        },
        indexes = {
                @Index(
                        name = "idx_prediction_match",
                        columnList = "match_id"
                ),
                @Index(
                        name = "idx_prediction_evaluation",
                        columnList = "innings_id, over_number, status"
                )
        }
)
public class Prediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false)
    private Match match;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "innings_id", nullable = false)
    private Innings innings;

    @Column(name = "over_number", nullable = false)
    private int overNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PredictionBucket bucket;

    @Column(name = "actual_runs")
    private Integer actualRuns;

    @Enumerated(EnumType.STRING)
    @Column(name = "actual_bucket", length = 20)
    private PredictionBucket actualBucket;

    @Column(nullable = false)
    private int points = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PredictionStatus status =
            PredictionStatus.PENDING;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime evaluatedAt;

    public Prediction() {
    }

    @PrePersist
    public void prePersist() {

        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }

        if (status == null) {
            status = PredictionStatus.PENDING;
        }
    }

    // Getters and Setters

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Match getMatch() {
        return match;
    }

    public void setMatch(Match match) {
        this.match = match;
    }

    public Innings getInnings() {
        return innings;
    }

    public void setInnings(Innings innings) {
        this.innings = innings;
    }

    public int getOverNumber() {
        return overNumber;
    }

    public void setOverNumber(int overNumber) {
        this.overNumber = overNumber;
    }

    public PredictionBucket getBucket() {
        return bucket;
    }

    public void setBucket(PredictionBucket bucket) {
        this.bucket = bucket;
    }

    public Integer getActualRuns() {
        return actualRuns;
    }

    public void setActualRuns(Integer actualRuns) {
        this.actualRuns = actualRuns;
    }

    public PredictionBucket getActualBucket() {
        return actualBucket;
    }

    public void setActualBucket(
            PredictionBucket actualBucket) {

        this.actualBucket = actualBucket;
    }

    public int getPoints() {
        return points;
    }

    public void setPoints(int points) {
        this.points = points;
    }

    public PredictionStatus getStatus() {
        return status;
    }

    public void setStatus(PredictionStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getEvaluatedAt() {
        return evaluatedAt;
    }

    public void setEvaluatedAt(
            LocalDateTime evaluatedAt) {

        this.evaluatedAt = evaluatedAt;
    }
}

