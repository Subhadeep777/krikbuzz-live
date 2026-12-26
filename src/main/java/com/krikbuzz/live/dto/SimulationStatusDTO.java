package com.krikbuzz.live.dto;

public record SimulationStatusDTO(
        Long matchId,
        String status,
        int inningsNumber,
        int deliveriesGenerated,
        int runs,
        int wickets,
        int legalBalls,
        int intervalMillis,
        Long seed,
        String message
) {}