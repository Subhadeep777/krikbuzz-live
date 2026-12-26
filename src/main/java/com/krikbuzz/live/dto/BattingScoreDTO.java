
package com.krikbuzz.live.dto;

public class BattingScoreDTO {

    private Long playerId;
    private String playerName;

    private int runs;
    private int balls;
    private int fours;
    private int sixes;

    private boolean out;
    private String dismissal = "not out";

    public BattingScoreDTO() {
    }

    public BattingScoreDTO(Long playerId, String playerName) {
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

    public int getRuns() {
        return runs;
    }

    public void setRuns(int runs) {
        this.runs = runs;
    }

    public int getBalls() {
        return balls;
    }

    public void setBalls(int balls) {
        this.balls = balls;
    }

    public int getFours() {
        return fours;
    }

    public void setFours(int fours) {
        this.fours = fours;
    }

    public int getSixes() {
        return sixes;
    }

    public void setSixes(int sixes) {
        this.sixes = sixes;
    }

    public boolean isOut() {
        return out;
    }

    public void setOut(boolean out) {
        this.out = out;
    }

    public String getDismissal() {
        return dismissal;
    }

    public void setDismissal(String dismissal) {
        this.dismissal = dismissal;
    }

    public double getStrikeRate() {

        if (balls == 0) {
            return 0.0;
        }

        double strikeRate = (runs * 100.0) / balls;

        return Math.round(strikeRate * 100.0) / 100.0;
    }
}
