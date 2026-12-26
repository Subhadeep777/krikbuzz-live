package com.krikbuzz.live.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class LiveScoreDTO {

    private Long matchId;

    private String team1;
    private String team2;

    private String team1ShortName;
    private String team2ShortName;

    private String matchFormat;
    private String venue;
    private LocalDateTime matchDate;

    private String status;
    private String tossWinner;
    private String tossDecision;

    private String winner;
    private String result;

    private Long currentInningsId;
    private int currentInningsNumber;

    private String battingTeam;
    private String bowlingTeam;

    private int totalRuns;
    private int totalWickets;
    private int legalBalls;
    private int extras;

    private String overs;
    private double currentRunRate;

    private Integer target;
    private Integer runsRequired;
    private Integer ballsRemaining;
    private Double requiredRunRate;

    private String latestCommentary;

    private List<ScorecardDTO> innings =
            new ArrayList<>();

    private List<BattingScoreDTO> batting =
            new ArrayList<>();

    private List<BowlingScoreDTO> bowling =
            new ArrayList<>();

    private List<RecentBallDTO> recentBalls =
            new ArrayList<>();

    public LiveScoreDTO() {
    }

    public Long getMatchId() {
        return matchId;
    }

    public void setMatchId(Long matchId) {
        this.matchId = matchId;
    }

    public String getTeam1() {
        return team1;
    }

    public void setTeam1(String team1) {
        this.team1 = team1;
    }

    public String getTeam2() {
        return team2;
    }

    public void setTeam2(String team2) {
        this.team2 = team2;
    }

    public String getTeam1ShortName() {
        return team1ShortName;
    }

    public void setTeam1ShortName(String team1ShortName) {
        this.team1ShortName = team1ShortName;
    }

    public String getTeam2ShortName() {
        return team2ShortName;
    }

    public void setTeam2ShortName(String team2ShortName) {
        this.team2ShortName = team2ShortName;
    }

    public String getMatchFormat() {
        return matchFormat;
    }

    public void setMatchFormat(String matchFormat) {
        this.matchFormat = matchFormat;
    }

    public String getVenue() {
        return venue;
    }

    public void setVenue(String venue) {
        this.venue = venue;
    }

    public LocalDateTime getMatchDate() {
        return matchDate;
    }

    public void setMatchDate(LocalDateTime matchDate) {
        this.matchDate = matchDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getTossWinner() {
        return tossWinner;
    }

    public void setTossWinner(String tossWinner) {
        this.tossWinner = tossWinner;
    }

    public String getTossDecision() {
        return tossDecision;
    }

    public void setTossDecision(String tossDecision) {
        this.tossDecision = tossDecision;
    }

    public String getWinner() {
        return winner;
    }

    public void setWinner(String winner) {
        this.winner = winner;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public Long getCurrentInningsId() {
        return currentInningsId;
    }

    public void setCurrentInningsId(Long currentInningsId) {
        this.currentInningsId = currentInningsId;
    }

    public int getCurrentInningsNumber() {
        return currentInningsNumber;
    }

    public void setCurrentInningsNumber(
            int currentInningsNumber) {
        this.currentInningsNumber = currentInningsNumber;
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

    public int getLegalBalls() {
        return legalBalls;
    }

    public void setLegalBalls(int legalBalls) {
        this.legalBalls = legalBalls;
    }

    public int getExtras() {
        return extras;
    }

    public void setExtras(int extras) {
        this.extras = extras;
    }

    public String getOvers() {
        return overs;
    }

    public void setOvers(String overs) {
        this.overs = overs;
    }

    public double getCurrentRunRate() {
        return currentRunRate;
    }

    public void setCurrentRunRate(double currentRunRate) {
        this.currentRunRate = currentRunRate;
    }

    public Integer getTarget() {
        return target;
    }

    public void setTarget(Integer target) {
        this.target = target;
    }

    public Integer getRunsRequired() {
        return runsRequired;
    }

    public void setRunsRequired(Integer runsRequired) {
        this.runsRequired = runsRequired;
    }

    public Integer getBallsRemaining() {
        return ballsRemaining;
    }

    public void setBallsRemaining(Integer ballsRemaining) {
        this.ballsRemaining = ballsRemaining;
    }

    public Double getRequiredRunRate() {
        return requiredRunRate;
    }

    public void setRequiredRunRate(Double requiredRunRate) {
        this.requiredRunRate = requiredRunRate;
    }

    public String getLatestCommentary() {
        return latestCommentary;
    }

    public void setLatestCommentary(String latestCommentary) {
        this.latestCommentary = latestCommentary;
    }

    public List<ScorecardDTO> getInnings() {
        return innings;
    }

    public void setInnings(List<ScorecardDTO> innings) {
        this.innings = innings;
    }

    public List<BattingScoreDTO> getBatting() {
        return batting;
    }

    public void setBatting(List<BattingScoreDTO> batting) {
        this.batting = batting;
    }

    public List<BowlingScoreDTO> getBowling() {
        return bowling;
    }

    public void setBowling(List<BowlingScoreDTO> bowling) {
        this.bowling = bowling;
    }

    public List<RecentBallDTO> getRecentBalls() {
        return recentBalls;
    }

    public void setRecentBalls(List<RecentBallDTO> recentBalls) {
        this.recentBalls = recentBalls;
    }

    public String getScore() {
        return totalRuns + "/" + totalWickets;
    }
}