package dev.boujemaaoui.chess.gameservice.rating;

import dev.boujemaaoui.chess.gameservice.game.Game;
import dev.boujemaaoui.chess.gameservice.player.Player;
import dev.boujemaaoui.chess.gameservice.player.PlayerRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RatingService {

    private final PlayerRepository playerRepository;

    public RatingService(PlayerRepository playerRepository) {
        this.playerRepository = playerRepository;
    }

    /**
     * Met à jour le classement des deux joueurs d'une partie qui vient de se terminer. Doit être appelé
     * dans la transaction qui enregistre le résultat : classement et résultat sont validés ensemble.
     * Les joueurs sont verrouillés pendant le calcul, pour qu'une autre partie qui se termine au même
     * moment ne fasse pas perdre une mise à jour.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void applyResult(Game game) {
        List<Player> players = playerRepository.findAllForUpdate(List.of(game.getWhite().getId(), game.getBlack().getId()));
        Player white = find(players, game.getWhite().getId());
        Player black = find(players, game.getBlack().getId());

        double whiteScore = switch (game.getResult()) {
            case WHITE_WINS -> 1;
            case BLACK_WINS -> 0;
            case DRAW -> 0.5;
            case ONGOING -> throw new IllegalStateException("Game " + game.getId() + " is not finished");
        };
        int whiteChange = EloCalculator.ratingChange(white.getRating(), black.getRating(), whiteScore, white.getGamesPlayed());
        int blackChange = EloCalculator.ratingChange(black.getRating(), white.getRating(), 1 - whiteScore, black.getGamesPlayed());

        white.applyRatingChange(whiteChange);
        black.applyRatingChange(blackChange);
        game.recordRatingChanges(whiteChange, blackChange);
    }

    private static Player find(List<Player> players, long id) {
        return players.stream().filter(player -> player.getId() == id).findFirst().orElseThrow();
    }
}
