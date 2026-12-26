
package com.krikbuzz.live.repository;

import com.krikbuzz.live.entity.Innings;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InningsRepository
        extends JpaRepository<Innings, Long> {

    // Find all innings of a match
    List<Innings> findByMatchId(Long matchId);

    // Find a specific innings
    Optional<Innings> findByMatchIdAndInningsNumber(
            Long matchId,
            int inningsNumber
    );

    // Find innings by status
    List<Innings> findByStatus(String status);

    // Prevent duplicate innings
    boolean existsByMatchIdAndInningsNumber(
            Long matchId,
            int inningsNumber
    );

    // ==========================================
    // DATABASE LOCKING
    // ==========================================

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Innings i WHERE i.id = :id")
    Optional<Innings> findByIdForUpdate(
            @Param("id") Long id
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT i FROM Innings i
            WHERE i.match.id = :matchId
            AND i.inningsNumber = :inningsNumber
            """)
    Optional<Innings> findByMatchAndNumberForUpdate(
            @Param("matchId") Long matchId,
            @Param("inningsNumber") int inningsNumber
    );
}
