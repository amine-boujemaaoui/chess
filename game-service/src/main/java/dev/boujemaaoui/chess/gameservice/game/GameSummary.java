package dev.boujemaaoui.chess.gameservice.game;

import dev.boujemaaoui.chess.engine.GameResult;
import dev.boujemaaoui.chess.gameservice.player.PlayerSummary;
import java.time.Instant;

/** Partie résumée, pour les listes : sans la position ni les coups. */
public record GameSummary(
        Long id,
        PlayerSummary white,
        PlayerSummary black,
        GameState state,
        TimeControl timeControl,
        GameResult result,
        Termination termination,
        Integer whiteRatingChange,
        Integer blackRatingChange,
        Instant createdAt) {

    public static GameSummary from(Game game) {
        return new GameSummary(game.getId(), PlayerSummary.from(game.getWhite()), PlayerSummary.from(game.getBlack()),
                game.getState(), game.getTimeControl(), game.getResult(), game.getTermination(),
                game.getWhiteRatingChange(), game.getBlackRatingChange(), game.getCreatedAt());
    }
}
