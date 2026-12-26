package com.krikbuzz.live.controller;

import com.krikbuzz.live.dto.SimulationRequest;
import com.krikbuzz.live.dto.SimulationStatusDTO;
import com.krikbuzz.live.service.MatchSimulationService;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/simulation")
public class SimulationController {

    private final MatchSimulationService simulationService;

    public SimulationController(
            MatchSimulationService simulationService) {

        this.simulationService = simulationService;
    }

    // ==========================================
    // START SIMULATION
    // ==========================================

    @PostMapping("/start")
    public SimulationStatusDTO start(
            @RequestBody SimulationRequest request) {

        return simulationService.start(request);
    }

    // ==========================================
    // PAUSE SIMULATION
    // ==========================================

    @PostMapping("/pause")
    public SimulationStatusDTO pause() {

        return simulationService.pause();
    }

    // ==========================================
    // RESUME SIMULATION
    // ==========================================

    @PostMapping("/resume")
    public SimulationStatusDTO resume() {

        return simulationService.resume();
    }

    // ==========================================
    // STOP SIMULATION
    // ==========================================

    @PostMapping("/stop")
    public SimulationStatusDTO stop() {

        return simulationService.stop();
    }

    // ==========================================
    // GET SIMULATION STATUS
    // ==========================================

    @GetMapping("/status")
    public SimulationStatusDTO status() {

        return simulationService.status();
    }
}