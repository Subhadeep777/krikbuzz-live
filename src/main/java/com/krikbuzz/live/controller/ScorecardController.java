
package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.ScorecardDTO;
import com.krikbuzz.live.service.ScorecardService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ResponseEntity;

import java.util.List;

@RestController
@RequestMapping("/api/scorecards")
public class ScorecardController {

    private final ScorecardService scorecardService;

    public ScorecardController(
            ScorecardService scorecardService) {

        this.scorecardService = scorecardService;
    }

    // Get scorecard of a particular innings
    @GetMapping("/innings/{inningsId}")
    public ResponseEntity<ScorecardDTO> getInningsScorecard(
            @PathVariable Long inningsId) {

        return ResponseEntity.ok(
                scorecardService.getInningsScorecard(inningsId));
    }

    // Get complete match scorecard
    @GetMapping("/match/{matchId}")
    public ResponseEntity<List<ScorecardDTO>> getMatchScorecard(
            @PathVariable Long matchId) {

        return ResponseEntity.ok(
                scorecardService.getMatchScorecard(matchId));
    }
}
