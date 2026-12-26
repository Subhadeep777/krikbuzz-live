package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.ChatMessageDTO;
import com.krikbuzz.live.dto.ChatMessageRequest;
import com.krikbuzz.live.service.ChatService;
import com.krikbuzz.live.service.MatchIdResolver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/matches/{matchId}/chat")
public class ChatController {

    private static final Logger log =
            LoggerFactory.getLogger(ChatController.class);

    private final ChatService chatService;

    private final SimpMessagingTemplate messagingTemplate;

    private final MatchIdResolver matchIdResolver;

    public ChatController(
            ChatService chatService,
            SimpMessagingTemplate messagingTemplate,
            MatchIdResolver matchIdResolver) {

        this.chatService = chatService;
        this.messagingTemplate = messagingTemplate;
        this.matchIdResolver = matchIdResolver;
    }

    // ==========================================
    // GET RECENT CHAT MESSAGES
    // ==========================================

    @GetMapping
    public List<ChatMessageDTO> getMessages(
            @PathVariable("matchId") String matchId) {

        return chatService.getRecentMessages(
                matchIdResolver.resolve(matchId)
        );
    }

    // ==========================================
    // SEND CHAT MESSAGE
    // ==========================================

    @PostMapping
    public ResponseEntity<ChatMessageDTO> sendMessage(
            @PathVariable("matchId") String matchId,
            @RequestBody ChatMessageRequest request,
            Authentication authentication) {

        // Validate authentication

        if (authentication == null ||
                !authentication.isAuthenticated() ||
                "anonymousUser".equals(authentication.getName())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required"
            );
        }

        // Resolve demo or numeric match ID

        Long actualMatchId = matchIdResolver.resolve(matchId);

        String email = authentication.getName();

        // Save message using existing service

        ChatMessageDTO message = chatService.sendMessage(
                actualMatchId,
                email,
                request.getText()
        );

        // Broadcast to existing match subscribers

        try {

            messagingTemplate.convertAndSend(
                    "/topic/match/" + actualMatchId + "/chat",
                    message
            );

        } catch (MessagingException exception) {

            log.warn(
                    "Chat message saved, but broadcast failed for match {}",
                    actualMatchId,
                    exception
            );
        }

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(message);
    }
}