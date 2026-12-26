
package com.krikbuzz.live.dto;

public class BowlingScoreDTO {

    private Long playerId;
    private String playerName;

    private int legalBalls;
    private int maidens;
    private int runs;
    private int wickets;
    private int wides;
    private int noBalls;

    // Default constructor
    public BowlingScoreDTO() {
    }

    // Parameterized constructor
    public BowlingScoreDTO(Long playerId, String playerName) {
        this.playerId = playerId;
        this.playerName = playerName;
    }

    public Long getPlayerId() {
        return playerId;
    }

    public void setPlayerId(Long playerId) {
        this.playerId = playerId;
    }

    public String getPlayerName() {
        return playerName;
    }

    public void setPlayerName(String playerName) {
        this.playerName = playerName;
    }

    public int getLegalBalls() {
        return legalBalls;
    }

    public void setLegalBalls(int legalBalls) {
        this.legalBalls = legalBalls;
    }

    public int getMaidens() {
        return maidens;
    }

    public void setMaidens(int maidens) {
        this.maidens = maidens;
    }

    public int getRuns() {
        return runs;
    }

    public void setRuns(int runs) {
        this.runs = runs;
    }

    public int getWickets() {
        return wickets;
    }

    public void setWickets(int wickets) {
        this.wickets = wickets;
    }

    public int getWides() {
        return wides;
    }

    public void setWides(int wides) {
        this.wides = wides;
    }

    public int getNoBalls() {
        return noBalls;
    }

    public void setNoBalls(int noBalls) {
        this.noBalls = noBalls;
    }

    // Calculate overs
    public String getOvers() {

        int completedOvers = legalBalls / 6;
        int remainingBalls = legalBalls % 6;

        return completedOvers + "." + remainingBalls;
    }

    // Calculate economy rate
    public double getEconomy() {

        if (legalBalls == 0) {
            return 0.0;
        }

        double economy = (runs * 6.0) / legalBalls;

        return Math.round(economy * 100.0) / 100.0;
    }
}

