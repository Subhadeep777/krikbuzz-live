package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.SimulationRequest;
import com.krikbuzz.live.dto.SimulationStatusDTO;

import com.krikbuzz.live.service.BallFeedService;
import com.krikbuzz.live.service.ContinuousDemoService;
import com.krikbuzz.live.service.MatchSimulationService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ContestApiController {

    private final BallFeedService ballFeedService;
    private final ContinuousDemoService demo;
    private final MatchSimulationService simulation;

    public ContestApiController(
            BallFeedService ballFeedService,
            ContinuousDemoService demo,
            MatchSimulationService simulation) {

        this.ballFeedService = ballFeedService;
        this.demo = demo;
        this.simulation = simulation;
    }

    // HEALTH CHECK

    @GetMapping("/health")
    public Map<String, String> health(
            jakarta.servlet.http.HttpServletResponse response) {

        response.setHeader(
                "X-Server-Epoch-Millis",
                Long.toString(System.currentTimeMillis())
        );

        return Map.of("status", "ok");
    }

    // CURRENT DEMO ROUND

    @GetMapping("/matches/demo")
    public Map<String, Object> demoMatch() {

        var match = demo.latestDemo()
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.SERVICE_UNAVAILABLE,
                                "Demo has not started"
                        ));

        Map<String, Object> response =
                new LinkedHashMap<>();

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

    // SEQUENCE-BASED BALL FEED

    @GetMapping("/matches/{matchId}/balls")
    public BallFeedResponse getBalls(
            @PathVariable("matchId") String matchId,
            @RequestParam(
                    name = "since",
                    defaultValue = "0") long since) {

        return new BallFeedResponse(
                ballFeedService.getBallsAfter(matchId, since)
        );
    }

    // ADMIN SIMULATION

    @PostMapping("/matches/{matchId}/simulate")
    public SimulationStatusDTO simulate(
            @PathVariable("matchId") String matchId,
            @RequestBody(required = false)
            SimulationRequest request) {

        if ("demo".equals(matchId)) {

            return demo.ensureRunning();
        }

        long id;

        try {

            id = Long.parseLong(matchId);

            if (id <= 0) {
                throw new NumberFormatException();
            }

        } catch (NumberFormatException ex) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid match ID");
        }

        return simulation.start(
                new SimulationRequest(
                        id,
                        request == null
                                ? null
                                : request.intervalMillis(),

                        request == null
                                ? null
                                : request.seed()
                )
        );
    }

    public record BallFeedResponse(
            List<BallFeedService.BallEvent> balls
    ) {}
}