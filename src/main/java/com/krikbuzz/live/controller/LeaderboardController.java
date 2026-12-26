package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.LeaderboardDTO;
import com.krikbuzz.live.service.LeaderboardService;
import com.krikbuzz.live.service.MatchIdResolver;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/matches")
public class LeaderboardController {

    private final LeaderboardService leaderboardService;
    private final MatchIdResolver matchIdResolver;

    public LeaderboardController(
            LeaderboardService leaderboardService,
            MatchIdResolver matchIdResolver) {

        this.leaderboardService = leaderboardService;
        this.matchIdResolver = matchIdResolver;
    }

    // ==========================================
    // GET MATCH LEADERBOARD
    // ==========================================

    @GetMapping("/{matchId}/leaderboard")
    public List<LeaderboardDTO> getMatchLeaderboard(
            @PathVariable("matchId") String matchId) {

        return leaderboardService.getMatchLeaderboard(
                matchIdResolver.resolve(matchId)
        );
    }
}