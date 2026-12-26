package com.krikbuzz.live.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class MatchQuestionRequest {

    @NotBlank(message = "Question is required")
    @Size(max = 500, message = "Question is too long")
    private String question;

    public MatchQuestionRequest() {
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }
}
