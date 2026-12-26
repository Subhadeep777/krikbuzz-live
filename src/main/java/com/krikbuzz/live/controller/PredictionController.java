package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.PredictionRequest;
import com.krikbuzz.live.dto.PredictionResponse;
import com.krikbuzz.live.service.MatchIdResolver;
import com.krikbuzz.live.service.PredictionService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/matches")
public class PredictionController {

    private final PredictionService predictionService;
    private final MatchIdResolver matchIdResolver;

    public PredictionController(
            PredictionService predictionService,
            MatchIdResolver matchIdResolver) {

        this.predictionService = predictionService;
        this.matchIdResolver = matchIdResolver;
    }

    // ==========================================
    // SUBMIT FAN PREDICTION
    // ==========================================

    @PostMapping("/{matchId}/predictions")
    @ResponseStatus(HttpStatus.CREATED)
    public PredictionResponse submitPrediction(
            @PathVariable("matchId") String matchId,
            @Valid @RequestBody PredictionRequest request,
            Authentication authentication) {

        String email = getAuthenticatedEmail(authentication);

        return predictionService.submitPrediction(
                matchIdResolver.resolve(matchId),
                email,
                request
        );
    }

    // ==========================================
    // GET MY PREDICTIONS
    // ==========================================

    @GetMapping("/{matchId}/predictions/me")
    public List<PredictionResponse> getMyPredictions(
            @PathVariable("matchId") String matchId,
            Authentication authentication) {

        String email = getAuthenticatedEmail(authentication);

        return predictionService.getMyPredictions(
                matchIdResolver.resolve(matchId),
                email
        );
    }

    // ==========================================
    // GET AUTHENTICATED USER EMAIL
    // ==========================================

    private String getAuthenticatedEmail(
            Authentication authentication) {

        if (authentication == null ||
                !authentication.isAuthenticated() ||
                "anonymousUser".equals(authentication.getName())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Please log in to continue"
            );
        }

        return authentication.getName();
    }
}