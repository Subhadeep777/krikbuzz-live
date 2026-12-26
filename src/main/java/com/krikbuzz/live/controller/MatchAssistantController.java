package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.MatchQuestionRequest;
import com.krikbuzz.live.dto.MatchAnswerResponse;
import com.krikbuzz.live.service.MatchAssistantService;
import com.krikbuzz.live.service.MatchIdResolver;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches")
public class MatchAssistantController {

    private final MatchAssistantService matchAssistantService;
    private final MatchIdResolver matchIdResolver;

    public MatchAssistantController(
            MatchAssistantService matchAssistantService,
            MatchIdResolver matchIdResolver) {

        this.matchAssistantService = matchAssistantService;
        this.matchIdResolver = matchIdResolver;
    }

    // ==========================================
    // ASK THE MATCH
    // ==========================================

    @PostMapping("/{matchId}/ask")
    public MatchAnswerResponse askQuestion(
            @PathVariable("matchId") String matchId,
            @Valid @RequestBody MatchQuestionRequest request) {

        return matchAssistantService.askQuestion(
                matchIdResolver.resolve(matchId),
                request.getQuestion()
        );
    }
}