package dev.boujemaaoui.chess.gameservice.game;

import dev.boujemaaoui.chess.engine.Color;
import dev.boujemaaoui.chess.engine.Fen;
import dev.boujemaaoui.chess.engine.GameResult;
import dev.boujemaaoui.chess.gameservice.player.PlayerSummary;
import java.time.Instant;
import java.util.List;

/**
 * État complet d'une partie.
 *
 * @param whiteTimeMs temps restant des blancs, calculé par le serveur à l'instant de la réponse
 * @param blackTimeMs temps restant des noirs, calculé de la même façon
 */
public record GameResponse(
        Long id,
        PlayerSummary white,
        PlayerSummary black,
        GameState state,
        String fen,
        Color sideToMove,
        TimeControl timeControl,
        long whiteTimeMs,
        long blackTimeMs,
        List<MoveResponse> moves,
        Color drawOfferedBy,
        GameResult result,
        Termination termination,
        Integer whiteRatingChange,
        Integer blackRatingChange,
        Instant createdAt,
        Instant startedAt,
        Instant finishedAt) {

    public record MoveResponse(String uci, String san) {
    }

    public static GameResponse from(Game game, Instant now) {
        return new GameResponse(
                game.getId(),
                PlayerSummary.from(game.getWhite()),
                PlayerSummary.from(game.getBlack()),
                game.getState(),
                game.getFen(),
                Fen.parse(game.getFen()).sideToMove(),
                game.getTimeControl(),
                game.remainingMs(Color.WHITE, now),
                game.remainingMs(Color.BLACK, now),
                game.getMoves().stream().map(move -> new MoveResponse(move.uci(), move.san())).toList(),
                game.getDrawOfferedBy(),
                game.getResult(),
                game.getTermination(),
                game.getWhiteRatingChange(),
                game.getBlackRatingChange(),
                game.getCreatedAt(),
                game.getStartedAt(),
                game.getFinishedAt());
    }
}
