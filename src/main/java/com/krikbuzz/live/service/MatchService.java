
package com.krikbuzz.live.service;

import com.krikbuzz.live.entity.Match;
import com.krikbuzz.live.entity.Team;
import com.krikbuzz.live.repository.MatchRepository;
import com.krikbuzz.live.repository.TeamRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Locale;

@Service
public class MatchService {

    private final MatchRepository matchRepository;
    private final TeamRepository teamRepository;

    public MatchService(MatchRepository matchRepository,
                        TeamRepository teamRepository) {
        this.matchRepository = matchRepository;
        this.teamRepository = teamRepository;
    }

    // Create match
    public Match saveMatch(Match match) {

        if (match.getTeam1() == null ||
                match.getTeam2() == null ||
                match.getTeam1().getId() == null ||
                match.getTeam2().getId() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Both teams are required");
        }

        Team team1 = teamRepository
                .findById(match.getTeam1().getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Team 1 not found"));

        Team team2 = teamRepository
                .findById(match.getTeam2().getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Team 2 not found"));

        if (team1.getId().equals(team2.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Both teams cannot be the same");
        }

        match.setTeam1(team1);
        match.setTeam2(team2);
        match.setStatus("UPCOMING");

        return matchRepository.save(match);
    }

    // Get all matches
    public List<Match> getAllMatches() {
        return matchRepository.findAll();
    }

    // Get match by ID
    public Optional<Match> getMatchById(Long id) {
        return matchRepository.findById(id);
    }

    // Get matches by status
    public List<Match> getMatchesByStatus(String status) {
        return matchRepository.findByStatus(status);
    }

    // Get matches by format
    public List<Match> getMatchesByFormat(String format) {
        return matchRepository.findByMatchFormat(format);
    }

    // Delete match
    public void deleteMatch(Long id) {
        matchRepository.deleteById(id);
    }

    // Start match
    public Match startMatch(Long id) {

        Match match = matchRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Match not found"));

        if (!"UPCOMING".equals(match.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only upcoming matches can be started");
        }

        match.setStatus("LIVE");

        return matchRepository.save(match);
    }

    // Update toss information
    public Match updateToss(Long matchId,
                            Long tossWinnerId,
                            String tossDecision) {

        Match match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Match not found"));

        // Validate match status
        if (!"UPCOMING".equals(match.getStatus()) &&
                !"LIVE".equals(match.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Toss cannot be recorded for this match");
        }

        // Prevent duplicate toss registration
        if (match.getTossWinner() != null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Toss has already been recorded");
        }

        // Validate request
        if (tossWinnerId == null || tossDecision == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Toss winner and decision are required");
        }

        tossDecision = tossDecision.trim()
                .toUpperCase(Locale.ROOT);

        // Validate toss decision
        if (!"BAT".equals(tossDecision) &&
                !"BOWL".equals(tossDecision)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Toss decision must be BAT or BOWL");
        }

        // Validate toss winner
        Team tossWinner;

        if (match.getTeam1().getId().equals(tossWinnerId)) {

            tossWinner = match.getTeam1();

        } else if (match.getTeam2().getId().equals(tossWinnerId)) {

            tossWinner = match.getTeam2();

        } else {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Toss winner must belong to this match");
        }

        match.setTossWinner(tossWinner);
        match.setTossDecision(tossDecision);

        return matchRepository.save(match);
    }
}
