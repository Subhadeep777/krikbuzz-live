
package com.krikbuzz.live.dto;

import java.util.ArrayList;
import java.util.List;

public class ScorecardDTO {

    private Long matchId;
    private Long inningsId;

    private int inningsNumber;

    private String battingTeam;
    private String bowlingTeam;

    private int totalRuns;
    private int totalWickets;
    private int extras;
    private int legalBalls;

    private String status;

    private List<BattingScoreDTO> batting =
            new ArrayList<>();

    private List<BowlingScoreDTO> bowling =
            new ArrayList<>();

    public ScorecardDTO() {
    }

    public Long getMatchId() {
        return matchId;
    }

    public void setMatchId(Long matchId) {
        this.matchId = matchId;
    }

    public Long getInningsId() {
        return inningsId;
    }

    public void setInningsId(Long inningsId) {
        this.inningsId = inningsId;
    }

    public int getInningsNumber() {
        return inningsNumber;
    }

    public void setInningsNumber(int inningsNumber) {
        this.inningsNumber = inningsNumber;
    }

    public String getBattingTeam() {
        return battingTeam;
    }

    public void setBattingTeam(String battingTeam) {
        this.battingTeam = battingTeam;
    }

    public String getBowlingTeam() {
        return bowlingTeam;
    }

    public void setBowlingTeam(String bowlingTeam) {
        this.bowlingTeam = bowlingTeam;
    }

    public int getTotalRuns() {
        return totalRuns;
    }

    public void setTotalRuns(int totalRuns) {
        this.totalRuns = totalRuns;
    }

    public int getTotalWickets() {
        return totalWickets;
    }

    public void setTotalWickets(int totalWickets) {
        this.totalWickets = totalWickets;
    }

    public int getExtras() {
        return extras;
    }

    public void setExtras(int extras) {
        this.extras = extras;
    }

    public int getLegalBalls() {
        return legalBalls;
    }

    public void setLegalBalls(int legalBalls) {
        this.legalBalls = legalBalls;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public List<BattingScoreDTO> getBatting() {
        return batting;
    }

    public void setBatting(
            List<BattingScoreDTO> batting) {

        this.batting = batting;
    }

    public List<BowlingScoreDTO> getBowling() {
        return bowling;
    }

    public void setBowling(
            List<BowlingScoreDTO> bowling) {

        this.bowling = bowling;
    }

    // Calculate overs
    public String getOvers() {

        return (legalBalls / 6)
                + "." + (legalBalls % 6);
    }

    // Calculate current run rate
    public double getRunRate() {

        if (legalBalls == 0) {
            return 0.0;
        }

        double runRate =
                (totalRuns * 6.0) / legalBalls;

        return Math.round(runRate * 100.0) / 100.0;
    }

    // Generate formatted score
    public String getScore() {

        return totalRuns + "/" + totalWickets;
    }
}
