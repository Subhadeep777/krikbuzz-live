package com.krikbuzz.live.dto;

public class ChatMessageRequest {

    private String text;

    public ChatMessageRequest() {
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
