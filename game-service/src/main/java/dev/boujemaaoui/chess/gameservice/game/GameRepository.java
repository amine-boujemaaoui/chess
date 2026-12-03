package dev.boujemaaoui.chess.gameservice.game;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GameRepository extends JpaRepository<Game, Long> {

    @EntityGraph(attributePaths = {"white", "black"})
    Page<Game> findByState(GameState state, Pageable pageable);

    /** Parties commencées ou terminées d'un joueur, quelle que soit sa couleur. */
    @EntityGraph(attributePaths = {"white", "black"})
    @Query("""
            select g from Game g
            where g.state <> dev.boujemaaoui.chess.gameservice.game.GameState.WAITING
              and (g.white.id = :playerId or g.black.id = :playerId)
            """)
    Page<Game> findHistory(long playerId, Pageable pageable);

    /** Parties en cours dont le joueur qui a le trait a épuisé son temps. */
    @Query("""
            select g.id from Game g
            where g.state = dev.boujemaaoui.chess.gameservice.game.GameState.IN_PROGRESS
              and g.clockDeadline <= :now
            """)
    List<Long> findIdsWithExpiredClock(Instant now);
}
