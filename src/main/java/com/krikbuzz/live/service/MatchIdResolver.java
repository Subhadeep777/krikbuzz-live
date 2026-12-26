package com.krikbuzz.live.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MatchIdResolver {

    private final ContinuousDemoService demo;

    public MatchIdResolver(ContinuousDemoService demo) {
        this.demo = demo;
    }

    public Long resolve(String matchId) {

        if ("demo".equals(matchId)) {
            return demo.currentMatchId();
        }

        try {
            long id = Long.parseLong(matchId);

            if (id <= 0) {
                throw new NumberFormatException();
            }

            return id;

        } catch (NumberFormatException ex) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid match ID"
            );
        }
    }
}