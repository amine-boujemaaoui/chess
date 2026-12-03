package dev.boujemaaoui.chess.gameservice.player;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    Optional<Player> findByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCase(String username);

    /**
     * Charge des joueurs en verrouillant leurs lignes jusqu'à la fin de la transaction, toujours dans
     * l'ordre des identifiants : deux transactions qui verrouillent les mêmes joueurs ne s'interbloquent pas.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Player p where p.id in :ids order by p.id")
    List<Player> findAllForUpdate(Collection<Long> ids);

    /** Joueurs qui ont au moins une partie terminée. */
    Page<Player> findByGamesPlayedGreaterThan(int gamesPlayed, Pageable pageable);
}
