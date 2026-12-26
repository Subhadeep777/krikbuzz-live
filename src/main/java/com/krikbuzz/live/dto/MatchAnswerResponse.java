package com.krikbuzz.live.dto;

public class MatchAnswerResponse {

    private Long matchId;
    private String question;
    private String answer;
    private String source;

    public MatchAnswerResponse() {
    }

    public MatchAnswerResponse(
            Long matchId,
            String question,
            String answer) {

        this(matchId, question, answer, "RULE_BASED");
    }

    public MatchAnswerResponse(
            Long matchId,
            String question,
            String answer,
            String source) {

        this.matchId = matchId;
        this.question = question;
        this.answer = answer;
        this.source = source;
    }

    public Long getMatchId() {
        return matchId;
    }

    public void setMatchId(Long matchId) {
        this.matchId = matchId;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}