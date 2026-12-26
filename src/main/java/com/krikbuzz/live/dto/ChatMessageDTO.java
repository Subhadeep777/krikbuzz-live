package com.krikbuzz.live.dto;

import java.time.LocalDateTime;

public class ChatMessageDTO {

    private Long id;
    private Long matchId;
    private Long userId;

    private String userName;
    private String role;
    private String text;

    private LocalDateTime createdAt;

    public ChatMessageDTO() {
    }

    public ChatMessageDTO(
            Long id,
            Long matchId,
            Long userId,
            String userName,
            String role,
            String text,
            LocalDateTime createdAt
    ) {

        this.id = id;
        this.matchId = matchId;
        this.userId = userId;
        this.userName = userName;
        this.role = role;
        this.text = text;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getMatchId() {
        return matchId;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUserName() {
        return userName;
    }

    public String getRole() {
        return role;
    }

    public String getText() {
        return text;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
