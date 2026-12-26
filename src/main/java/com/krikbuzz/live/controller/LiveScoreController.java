package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.LiveScoreDTO;
import com.krikbuzz.live.service.LiveScoreService;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/live-scores")
public class LiveScoreController {

    private final LiveScoreService liveScoreService;

    public LiveScoreController(
            LiveScoreService liveScoreService) {

        this.liveScoreService = liveScoreService;
    }

    // Get score of a particular match
    @GetMapping("/match/{matchId}")
    public LiveScoreDTO getLiveScore(
            @PathVariable Long matchId) {

        return liveScoreService.getLiveScore(matchId);
    }

    // Get all currently live matches
    @GetMapping("/live")
    public List<LiveScoreDTO> getAllLiveMatches() {

        return liveScoreService.getAllLiveMatches();
    }

    // Get scores of all matches
    @GetMapping
    public List<LiveScoreDTO> getAllMatchScores() {

        return liveScoreService.getAllMatchScores();
    }
}