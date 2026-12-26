package com.krikbuzz.live.dto;

public class RecentBallDTO {

    private Long ballId;

    private int overNumber;
    private int ballNumber;

    private String batsman;
    private String bowler;

    private int runs;
    private int extraRuns;
    private String extraType;

    private boolean wicket;
    private String wicketType;

    private String commentary;
    private String display;

    // Default constructor
    public RecentBallDTO() {
    }

    public Long getBallId() {
        return ballId;
    }

    public void setBallId(Long ballId) {
        this.ballId = ballId;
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

    public String getBatsman() {
        return batsman;
    }

    public void setBatsman(String batsman) {
        this.batsman = batsman;
    }

    public String getBowler() {
        return bowler;
    }

    public void setBowler(String bowler) {
        this.bowler = bowler;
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

    public String getDisplay() {
        return display;
    }

    public void setDisplay(String display) {
        this.display = display;
    }

    // Formatted delivery number
    public String getBallPosition() {
        return overNumber + "." + ballNumber;
    }

    // Total runs from this delivery
    public int getTotalRuns() {
        return runs + extraRuns;
    }

    // Check whether delivery is legal
    public boolean isLegalDelivery() {
        return !"WIDE".equalsIgnoreCase(extraType)
                && !"NO_BALL".equalsIgnoreCase(extraType);
    }
}
