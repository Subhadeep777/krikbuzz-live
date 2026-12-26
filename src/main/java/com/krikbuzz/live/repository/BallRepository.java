package com.krikbuzz.live.repository;

import com.krikbuzz.live.entity.Ball;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BallRepository
        extends JpaRepository<Ball, Long> {

    List<Ball> findByInningsIdOrderByIdAsc(
            Long inningsId);

    List<Ball> findByInningsIdAndOverNumberOrderByIdAsc(
            Long inningsId, int overNumber);

    List<Ball> findByBatsmanId(Long batsmanId);

    List<Ball> findByBowlerId(Long bowlerId);

    Optional<Ball> findTopByInningsIdOrderByIdDesc(
            Long inningsId);

    long countByInningsId(Long inningsId);
}
