package com.krikbuzz.live.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

public enum PredictionBucket {

    LOW,
    MEDIUM,
    HIGH;

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static PredictionBucket fromJson(String value) {

        if (value == null) {
            return null;
        }

        return switch (value.trim().toUpperCase(Locale.ROOT)) {

            case "LOW", "0-5" -> LOW;

            case "MEDIUM", "6-10" -> MEDIUM;

            case "HIGH", "11+" -> HIGH;

            default -> throw new IllegalArgumentException(
                    "Prediction bucket must be 0-5, 6-10 or 11+"
            );
        };
    }
}