package com.krikbuzz.live.controller;

import com.krikbuzz.live.entity.Match;
import com.krikbuzz.live.service.MatchService;
import com.krikbuzz.live.service.ContinuousDemoService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches")
public class MatchController {

    private final MatchService matchService;
    private final ContinuousDemoService demo;

    public MatchController(
            MatchService matchService,
            ContinuousDemoService demo) {

        this.matchService = matchService;
        this.demo = demo;
    }

    // Create match
    @PostMapping
    public Match addMatch(@RequestBody Match match) {
        return matchService.saveMatch(match);
    }

    // Get all matches, including the permanent demo alias.
    // Numeric-only mode preserves existing dashboard behavior.
    @GetMapping
    public List<Object> getAllMatches(
            @RequestParam(name = "numericOnly", defaultValue = "false")
            boolean numericOnly) {

        List<Object> result = new ArrayList<>();

        if (!numericOnly) {
            demo.latestDemo().ifPresent(match ->
                    result.add(toDemoMatch(match)));
        }

        result.addAll(matchService.getAllMatches());

        return result;
    }

    private Map<String, Object> toDemoMatch(Match match) {

        Map<String, Object> response = new LinkedHashMap<>();

        response.put("id", "demo");
        response.put("roundId", match.getId());
        response.put("status", match.getStatus());
        response.put("team1", match.getTeam1());
        response.put("team2", match.getTeam2());
        response.put("venue", match.getVenue());
        response.put("matchFormat", match.getMatchFormat());
        response.put("matchDate", match.getMatchDate());

        return response;
    }

    // Get match by ID
    @GetMapping("/{id}")
    public ResponseEntity<Match> getMatchById(
            @PathVariable Long id) {

        return matchService.getMatchById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // Get matches by status
    @GetMapping("/status/{status}")
    public List<Match> getMatchesByStatus(
            @PathVariable String status) {

        return matchService.getMatchesByStatus(status);
    }

    // Get matches by format
    @GetMapping("/format/{format}")
    public List<Match> getMatchesByFormat(
            @PathVariable String format) {

        return matchService.getMatchesByFormat(format);
    }

    // Delete match
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteMatch(
            @PathVariable Long id) {

        if (matchService.getMatchById(id).isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        matchService.deleteMatch(id);

        return ResponseEntity.noContent().build();
    }

    // Start match
    @PutMapping("/{id}/start")
    public ResponseEntity<Match> startMatch(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                matchService.startMatch(id));
    }

    // Update toss
    @PutMapping("/{id}/toss")
    public ResponseEntity<Match> updateToss(
            @PathVariable Long id,
            @RequestBody TossRequest request) {

        Match match = matchService.updateToss(
                id,
                request.getTossWinnerId(),
                request.getTossDecision());

        return ResponseEntity.ok(match);
    }

    // Toss request DTO
    public static class TossRequest {

        private Long tossWinnerId;
        private String tossDecision;

        public Long getTossWinnerId() {
            return tossWinnerId;
        }

        public void setTossWinnerId(Long tossWinnerId) {
            this.tossWinnerId = tossWinnerId;
        }

        public String getTossDecision() {
            return tossDecision;
        }

        public void setTossDecision(String tossDecision) {
            this.tossDecision = tossDecision;
        }
    }
}