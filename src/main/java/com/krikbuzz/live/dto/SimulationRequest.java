package com.krikbuzz.live.dto;

public record SimulationRequest(
        Long matchId,
        Integer intervalMillis,
        Long seed
) {}