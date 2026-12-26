package com.krikbuzz.live.service;

import com.krikbuzz.live.entity.Innings;
import com.krikbuzz.live.entity.Match;
import com.krikbuzz.live.entity.Player;
import com.krikbuzz.live.entity.Team;

import com.krikbuzz.live.repository.MatchRepository;
import com.krikbuzz.live.repository.PlayerRepository;
import com.krikbuzz.live.repository.TeamRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class DemoMatchService {

    private final TeamRepository teamRepository;
    private final PlayerRepository playerRepository;
    private final MatchRepository matchRepository;
    private final InningsService inningsService;

    public DemoMatchService(
            TeamRepository teamRepository,
            PlayerRepository playerRepository,
            MatchRepository matchRepository,
            InningsService inningsService) {

        this.teamRepository = teamRepository;
        this.playerRepository = playerRepository;
        this.matchRepository = matchRepository;
        this.inningsService = inningsService;
    }

    // ==========================================
    // DEMO MATCH RESPONSE
    // ==========================================

    public record DemoMatchResponse(
            Long matchId,
            Long inningsId,
            String team1,
            String team2,
            int playersCreated,
            String status,
            String message
    ) {}

    // ==========================================
    // MANUAL DEMO MATCH
    // ==========================================

    @Transactional
    public DemoMatchResponse createDemoMatch() {

        return createDemoMatch("Demo Cricket Ground");
    }

    // ==========================================
    // CREATE DEMO MATCH WITH CUSTOM VENUE
    // ==========================================

    @Transactional
    public DemoMatchResponse createDemoMatch(String venue) {

        String code = UUID.randomUUID()
                .toString()
                .substring(0, 8)
                .toUpperCase(Locale.ROOT);

        // Create fresh teams for the first demo round.

        Team team1 = teamRepository.save(new Team(
                "Kolkata Falcons (Demo " + code + ")",
                "KLF-" + code,
                "India"
        ));

        Team team2 = teamRepository.save(new Team(
                "Mumbai Thunder (Demo " + code + ")",
                "MBT-" + code,
                "India"
        ));

        // Create Kolkata Falcons players.

        createPlayers(team1, List.of(
                "Arjun Sen",
                "Rohan Das",
                "Ishaan Roy",
                "Dev Mehta",
                "Ayan Ghosh",
                "Kabir Bose",
                "Neel Dutta",
                "Aditya Pal",
                "Kunal Saha",
                "Ritvik Shah",
                "Samar Gupta"
        ));

        // Create Mumbai Thunder players.

        createPlayers(team2, List.of(
                "Vihaan Patil",
                "Shaurya Rao",
                "Aniket Joshi",
                "Reyansh Kulkarni",
                "Dhruv Naik",
                "Atharv More",
                "Manav Desai",
                "Yash Shetty",
                "Rudra Jadhav",
                "Parth Bhat",
                "Aarav Kale"
        ));

        // Create a live T20 match.

        Match match = new Match();

        match.setTeam1(team1);
        match.setTeam2(team2);
        match.setMatchFormat("T20");
        match.setVenue(venue);
        match.setMatchDate(LocalDateTime.now());
        match.setStatus("LIVE");

        // Kolkata wins the toss and bats first.

        match.setTossWinner(team1);
        match.setTossDecision("BAT");

        match = matchRepository.save(match);

        // Initialize the first innings.

        Innings innings = new Innings();

        innings.setMatch(match);
        innings.setInningsNumber(1);
        innings.setBattingTeam(team1);
        innings.setBowlingTeam(team2);

        innings = inningsService.saveInnings(innings);

        return new DemoMatchResponse(
                match.getId(),
                innings.getId(),
                team1.getName(),
                team2.getName(),
                22,
                match.getStatus(),
                "Demo match created. Ready for simulation."
        );
    }

    // ==========================================
    // CREATE NEXT CONTINUOUS DEMO ROUND
    // ==========================================

    @Transactional
    public long createNextDemoRound(Match previous) {

        // Reuse existing teams and players.

        Team team1 = teamRepository.findById(
                previous.getTeam1().getId()
        ).orElseThrow();

        Team team2 = teamRepository.findById(
                previous.getTeam2().getId()
        ).orElseThrow();

        // Create a fresh match without deleting old data.

        Match match = new Match();

        match.setTeam1(team1);
        match.setTeam2(team2);
        match.setMatchFormat("T20");
        match.setVenue(previous.getVenue());
        match.setMatchDate(LocalDateTime.now());
        match.setStatus("LIVE");

        match.setTossWinner(team1);
        match.setTossDecision("BAT");

        match = matchRepository.save(match);

        // Create first innings for the new round.

        Innings innings = new Innings();

        innings.setMatch(match);
        innings.setInningsNumber(1);
        innings.setBattingTeam(team1);
        innings.setBowlingTeam(team2);

        inningsService.saveInnings(innings);

        return match.getId();
    }

    // ==========================================
    // CREATE PLAYERS
    // ==========================================

    private void createPlayers(
            Team team,
            List<String> names) {

        List<Player> players = new ArrayList<>();

        for (int i = 0; i < names.size(); i++) {

            String role;

            String bowlingStyle = "NONE";

            if (i < 4) {

                role = "BATSMAN";

            } else if (i == 4) {

                role = "WICKET_KEEPER";

            } else if (i == 5) {

                role = "ALL_ROUNDER";

                bowlingStyle = "RIGHT_ARM_FAST";

            } else {

                role = "BOWLER";

                bowlingStyle = switch (i) {

                    case 6 -> "RIGHT_ARM_FAST";

                    case 7 -> "LEFT_ARM_FAST";

                    case 8 -> "RIGHT_ARM_OFF_SPIN";

                    case 9 -> "LEFT_ARM_ORTHODOX";

                    default -> "RIGHT_ARM_LEG_SPIN";
                };
            }

            String battingStyle = i % 3 == 0
                    ? "LEFT_HAND_BAT"
                    : "RIGHT_HAND_BAT";

            players.add(new Player(
                    names.get(i),
                    role,
                    battingStyle,
                    bowlingStyle,
                    team
            ));
        }

        playerRepository.saveAll(players);
    }
}