
package com.krikbuzz.live.dto;

public class LeaderboardDTO {

    private int rank;
    private Long userId;
    private String name;

    private long points;

    private int totalPredictions;
    private int correctPredictions;

    public LeaderboardDTO() {
    }

    public LeaderboardDTO(
            int rank,
            Long userId,
            String name,
            long points,
            int totalPredictions,
            int correctPredictions) {

        this.rank = rank;
        this.userId = userId;
        this.name = name;
        this.points = points;
        this.totalPredictions = totalPredictions;
        this.correctPredictions = correctPredictions;
    }

    public int getRank() {
        return rank;
    }

    public void setRank(int rank) {
        this.rank = rank;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long getPoints() {
        return points;
    }

    public void setPoints(long points) {
        this.points = points;
    }

    public int getTotalPredictions() {
        return totalPredictions;
    }

    public void setTotalPredictions(
            int totalPredictions) {

        this.totalPredictions = totalPredictions;
    }

    public int getCorrectPredictions() {
        return correctPredictions;
    }

    public void setCorrectPredictions(
            int correctPredictions) {

        this.correctPredictions = correctPredictions;
    }
}
