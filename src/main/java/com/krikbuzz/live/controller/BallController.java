package com.krikbuzz.live.controller;

import com.krikbuzz.live.entity.Ball;
import com.krikbuzz.live.service.BallService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/balls")
public class BallController {

    private final BallService ballService;

    public BallController(BallService ballService) {
        this.ballService = ballService;
    }

    // Record a new delivery
    @PostMapping
    public Ball addBall(@RequestBody Ball ball) {
        return ballService.saveBall(ball);
    }

    // Get all deliveries
    @GetMapping
    public List<Ball> getAllBalls() {
        return ballService.getAllBalls();
    }

    // Get delivery by ID
    @GetMapping("/{id}")
    public ResponseEntity<Ball> getBallById(
            @PathVariable Long id) {

        return ballService.getBallById(id)
                .map(ResponseEntity::ok)
                .orElseGet(() ->
                        ResponseEntity.notFound().build());
    }

    // Get all deliveries of an innings
    @GetMapping("/innings/{inningsId}")
    public List<Ball> getBallsByInnings(
            @PathVariable Long inningsId) {

        return ballService.getBallsByInnings(inningsId);
    }

    // Get deliveries of a specific over
    @GetMapping("/innings/{inningsId}/over/{overNumber}")
    public List<Ball> getBallsByOver(
            @PathVariable Long inningsId,
            @PathVariable int overNumber) {

        return ballService.getBallsByOver(
                inningsId, overNumber);
    }

    // Get batsman's deliveries
    @GetMapping("/batsman/{batsmanId}")
    public List<Ball> getBallsByBatsman(
            @PathVariable Long batsmanId) {

        return ballService.getBallsByBatsman(batsmanId);
    }

    // Get bowler's deliveries
    @GetMapping("/bowler/{bowlerId}")
    public List<Ball> getBallsByBowler(
            @PathVariable Long bowlerId) {

        return ballService.getBallsByBowler(bowlerId);
    }

    // Get latest delivery
    @GetMapping("/innings/{inningsId}/latest")
    public ResponseEntity<Ball> getLatestBall(
            @PathVariable Long inningsId) {

        return ballService.getLatestBall(inningsId)
                .map(ResponseEntity::ok)
                .orElseGet(() ->
                        ResponseEntity.notFound().build());
    }
}
