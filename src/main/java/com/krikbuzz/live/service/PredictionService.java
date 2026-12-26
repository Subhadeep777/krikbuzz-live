
package com.krikbuzz.live.service;

import com.krikbuzz.live.dto.PredictionRequest;
import com.krikbuzz.live.dto.PredictionResponse;

import com.krikbuzz.live.entity.Ball;
import com.krikbuzz.live.entity.Innings;
import com.krikbuzz.live.entity.Match;
import com.krikbuzz.live.entity.Prediction;
import com.krikbuzz.live.entity.PredictionStatus;
import com.krikbuzz.live.entity.User;

import com.krikbuzz.live.repository.BallRepository;
import com.krikbuzz.live.repository.InningsRepository;
import com.krikbuzz.live.repository.MatchRepository;
import com.krikbuzz.live.repository.PredictionRepository;
import com.krikbuzz.live.repository.UserRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
public class PredictionService {

    private final PredictionRepository predictionRepository;
    private final UserRepository userRepository;
    private final MatchRepository matchRepository;
    private final InningsRepository inningsRepository;
    private final BallRepository ballRepository;

    public PredictionService(
            PredictionRepository predictionRepository,
            UserRepository userRepository,
            MatchRepository matchRepository,
            InningsRepository inningsRepository,
            BallRepository ballRepository) {

        this.predictionRepository = predictionRepository;
        this.userRepository = userRepository;
        this.matchRepository = matchRepository;
        this.inningsRepository = inningsRepository;
        this.ballRepository = ballRepository;
    }

    // ==========================================
    // SUBMIT PREDICTION
    // ==========================================

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PredictionResponse submitPrediction(
            Long matchId,
            String email,
            PredictionRequest request) {

        // Validate request

        if (request == null ||
                request.getInnings() == null ||
                request.getOver() == null ||
                request.getBucket() == null ||
                request.getInnings() < 1 ||
                request.getOver() < 1) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid prediction request"
            );
        }

        // Find authenticated user

        User user = findUser(email);

        // Check match existence without loading
        // the match entity before acquiring the lock

        if (!matchRepository.existsById(matchId)) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Match not found"
            );
        }

        // ==========================================
        // ACQUIRE DATABASE ROW LOCK
        // ==========================================

        Innings innings = inningsRepository
                .findByMatchAndNumberForUpdate(
                        matchId,
                        request.getInnings()
                )
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Innings not found"
                        )
                );

        // Read match after acquiring innings lock

        Match match = innings.getMatch();

        // Match must be LIVE

        if (!"LIVE".equals(match.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Predictions are allowed only during live matches"
            );
        }

        // Innings must be active

        if (!"IN_PROGRESS".equals(innings.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Innings is not in progress"
            );
        }

        // ==========================================
        // PREVENT DUPLICATE PREDICTIONS
        // ==========================================

        boolean alreadyExists = predictionRepository
                .existsByUserIdAndInningsIdAndOverNumber(
                        user.getId(),
                        innings.getId(),
                        request.getOver()
                );

        if (alreadyExists) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You have already predicted this over"
            );
        }

        // ==========================================
        // CALCULATE NEXT AVAILABLE OVER
        // ==========================================

        int nextOver = calculateNextOver(innings);

        // Validate match format over limit

        int maxOvers = getMaxOvers(
                match.getMatchFormat()
        );

        if (nextOver > maxOvers) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No more overs available for prediction"
            );
        }

        // Prevent predictions for started
        // or completed overs

        if (request.getOver() != nextOver) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "You can only predict over " + nextOver
            );
        }

        // ==========================================
        // CREATE PREDICTION
        // ==========================================

        Prediction prediction = new Prediction();

        prediction.setUser(user);
        prediction.setMatch(match);
        prediction.setInnings(innings);
        prediction.setOverNumber(nextOver);
        prediction.setBucket(request.getBucket());

        prediction.setStatus(
                PredictionStatus.PENDING
        );

        prediction.setPoints(0);

        // ==========================================
        // SAVE PREDICTION
        // ==========================================

        try {

            Prediction savedPrediction =
                    predictionRepository.saveAndFlush(
                            prediction
                    );

            return new PredictionResponse(
                    savedPrediction
            );

        } catch (DataIntegrityViolationException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Prediction could not be saved because of a database constraint",
                    exception
            );
        }
    }

    // ==========================================
    // GET USER PREDICTIONS FOR A MATCH
    // ==========================================

    @Transactional(readOnly = true)
    public List<PredictionResponse> getMyPredictions(
            Long matchId,
            String email) {

        User user = findUser(email);

        if (!matchRepository.existsById(matchId)) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Match not found"
            );
        }

        return predictionRepository
                .findByUserIdAndMatchIdOrderByIdDesc(
                        user.getId(),
                        matchId
                )
                .stream()
                .map(PredictionResponse::new)
                .toList();
    }

    // ==========================================
    // FIND AUTHENTICATED USER
    // ==========================================

    private User findUser(String email) {

        if (email == null || email.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Please log in to continue"
            );
        }

        return userRepository.findByEmail(
                        email.trim()
                                .toLowerCase(Locale.ROOT)
                )
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "User not found"
                        )
                );
    }

    // ==========================================
    // CALCULATE NEXT AVAILABLE OVER
    // ==========================================

    private int calculateNextOver(Innings innings) {

        int legalBalls = innings.getLegalBalls();

        int currentOver = legalBalls / 6 + 1;

        // If a legal delivery has already been bowled,
        // predict the following over.

        if (legalBalls % 6 != 0) {

            return currentOver + 1;
        }

        // Check whether an illegal delivery has
        // already started the current over.

        List<Ball> deliveries = ballRepository
                .findByInningsIdOrderByIdAsc(
                        innings.getId()
                );

        int countedLegalBalls = 0;

        for (Ball ball : deliveries) {

            String extraType = ball.getExtraType();

            boolean legalDelivery =
                    !"WIDE".equalsIgnoreCase(extraType) &&
                            !"NO_BALL".equalsIgnoreCase(extraType);

            if (countedLegalBalls == legalBalls) {

                // A delivery has already started this over.

                return currentOver + 1;
            }

            if (legalDelivery) {

                countedLegalBalls++;
            }
        }

        return currentOver;
    }

    // ==========================================
    // MATCH FORMAT OVER LIMIT
    // ==========================================

    private int getMaxOvers(String format) {

        if (format == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Match format is required"
            );
        }

        return switch (
                format.trim().toUpperCase(Locale.ROOT)
                ) {

            case "T20" -> 20;

            case "ODI" -> 50;

            case "TEST" -> Integer.MAX_VALUE;

            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported match format"
            );
        };
    }
}
