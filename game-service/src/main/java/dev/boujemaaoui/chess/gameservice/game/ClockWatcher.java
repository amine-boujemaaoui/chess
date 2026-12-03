package dev.boujemaaoui.chess.gameservice.game;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Détecte la perte au temps quand le joueur qui a le trait ne joue plus, même déconnecté. Les
 * heures limites sont lues en base : la surveillance reprend d'elle-même après un redémarrage.
 */
@Component
public class ClockWatcher {

    private static final Logger LOGGER = LoggerFactory.getLogger(ClockWatcher.class);

    private final GameRepository gameRepository;
    private final GameService gameService;
    private final Clock clock;

    public ClockWatcher(GameRepository gameRepository, GameService gameService, Clock clock) {
        this.gameRepository = gameRepository;
        this.gameService = gameService;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 1000)
    public void timeOutExpiredGames() {
        for (long gameId : gameRepository.findIdsWithExpiredClock(clock.instant())) {
            try {
                gameService.timeOut(gameId);
            } catch (OptimisticLockingFailureException e) {
                // Un coup ou une autre fin de partie est passé juste avant ; le prochain passage revérifie.
                LOGGER.debug("Game {} changed while timing out", gameId);
            }
        }
    }
}
