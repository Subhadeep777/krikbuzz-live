package com.krikbuzz.live.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "balls")
public class Ball {

    @jakarta.persistence.Column(name = "recorded_at_epoch_ms")
    private Long recordedAtEpochMs;

    @jakarta.persistence.PrePersist
    public void stampRecordedAt() {
        if (recordedAtEpochMs == null) {
            recordedAtEpochMs = System.currentTimeMillis();
        }
    }

    public Long getRecordedAtEpochMs() {
        return recordedAtEpochMs;
    }


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "innings_id", nullable = false)
    private Innings innings;

    @ManyToOne
    @JoinColumn(name = "batsman_id", nullable = false)
    private Player batsman;

    @ManyToOne
    @JoinColumn(name = "bowler_id", nullable = false)
    private Player bowler;

    private int overNumber;

    private int ballNumber;

    private int runs = 0;

    private int extraRuns = 0;

    private String extraType = "NONE";

    private boolean wicket = false;

    private String wicketType;

    private String commentary;

    // Stores the source of the generated commentary
    @Column(name = "commentary_source", length = 32)
    private String commentarySource;

    public Ball() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Innings getInnings() {
        return innings;
    }

    public void setInnings(Innings innings) {
        this.innings = innings;
    }

    public Player getBatsman() {
        return batsman;
    }

    public void setBatsman(Player batsman) {
        this.batsman = batsman;
    }

    public Player getBowler() {
        return bowler;
    }

    public void setBowler(Player bowler) {
        this.bowler = bowler;
    }

    public int getOverNumber() {
        return overNumber;
    }

    public void setOverNumber(int overNumber) {
        this.overNumber = overNumber;
    }

    public int getBallNumber() {
        return ballNumber;
    }

    public void setBallNumber(int ballNumber) {
        this.ballNumber = ballNumber;
    }

    public int getRuns() {
        return runs;
    }

    public void setRuns(int runs) {
        this.runs = runs;
    }

    public int getExtraRuns() {
        return extraRuns;
    }

    public void setExtraRuns(int extraRuns) {
        this.extraRuns = extraRuns;
    }

    public String getExtraType() {
        return extraType;
    }

    public void setExtraType(String extraType) {
        this.extraType = extraType;
    }

    public boolean isWicket() {
        return wicket;
    }

    public void setWicket(boolean wicket) {
        this.wicket = wicket;
    }

    public String getWicketType() {
        return wicketType;
    }

    public void setWicketType(String wicketType) {
        this.wicketType = wicketType;
    }

    public String getCommentary() {
        return commentary;
    }

    public void setCommentary(String commentary) {
        this.commentary = commentary;
    }

    // AI commentary source

    public String getCommentarySource() {
        return commentarySource;
    }

    public void setCommentarySource(
            String commentarySource) {

        this.commentarySource = commentarySource;
    }
}