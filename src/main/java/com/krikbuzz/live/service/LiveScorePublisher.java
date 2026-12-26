package com.krikbuzz.live.service;

import com.krikbuzz.live.dto.LiveScoreDTO;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

@Service
public class LiveScorePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    private final LiveScoreService liveScoreService;

    public LiveScorePublisher(
            SimpMessagingTemplate messagingTemplate,
            LiveScoreService liveScoreService) {

        this.messagingTemplate = messagingTemplate;
        this.liveScoreService = liveScoreService;
    }

    // Broadcast updated match score
    public void publishLiveScore(Long matchId) {

        LiveScoreDTO liveScore =
                liveScoreService.getLiveScore(matchId);

        // Broadcast to individual match subscribers
        messagingTemplate.convertAndSend(
                "/topic/match/" + matchId,
                liveScore
        );

        // Broadcast to homepage subscribers
        messagingTemplate.convertAndSend(
                "/topic/live-scores",
                liveScore
        );
    }
}
