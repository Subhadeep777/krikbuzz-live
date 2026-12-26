

package com.krikbuzz.live.controller;

import com.krikbuzz.live.entity.Innings;
import com.krikbuzz.live.service.InningsService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/innings")
public class InningsController {

    private final InningsService inningsService;

    public InningsController(InningsService inningsService) {
        this.inningsService = inningsService;
    }

    // Create new innings
    @PostMapping
    public Innings addInnings(@RequestBody Innings innings) {
        return inningsService.saveInnings(innings);
    }

    // Get all innings
    @GetMapping
    public List<Innings> getAllInnings() {
        return inningsService.getAllInnings();
    }

    // Get innings by ID
    @GetMapping("/{id}")
    public ResponseEntity<Innings> getInningsById(
            @PathVariable Long id) {

        return inningsService.getInningsById(id)
                .map(ResponseEntity::ok)
                .orElseGet(() ->
                        ResponseEntity.notFound().build());
    }

    // Get all innings of a match
    @GetMapping("/match/{matchId}")
    public List<Innings> getInningsByMatchId(
            @PathVariable Long matchId) {

        return inningsService.getInningsByMatchId(matchId);
    }

    // Get specific innings of a match
    @GetMapping("/match/{matchId}/number/{inningsNumber}")
    public ResponseEntity<Innings> getInningsByMatchAndNumber(
            @PathVariable Long matchId,
            @PathVariable int inningsNumber) {

        return inningsService
                .getInningsByMatchAndNumber(matchId, inningsNumber)
                .map(ResponseEntity::ok)
                .orElseGet(() ->
                        ResponseEntity.notFound().build());
    }

    // Get innings by status
    @GetMapping("/status/{status}")
    public List<Innings> getInningsByStatus(
            @PathVariable String status) {

        return inningsService.getInningsByStatus(status);
    }

    // Complete innings
    @PutMapping("/{id}/complete")
    public ResponseEntity<Innings> completeInnings(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                inningsService.completeInnings(id));
    }
}


