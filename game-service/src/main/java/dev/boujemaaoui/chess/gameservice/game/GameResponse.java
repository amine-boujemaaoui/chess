package dev.boujemaaoui.chess.gameservice.game;

import dev.boujemaaoui.chess.engine.Color;
import dev.boujemaaoui.chess.engine.Fen;
import dev.boujemaaoui.chess.engine.GameResult;
import dev.boujemaaoui.chess.gameservice.player.PlayerSummary;
import java.time.Instant;
import java.util.List;

/** État complet d'une partie. */
public record GameResponse(
        Long id,
        PlayerSummary white,
        PlayerSummary black,
        GameState state,
        String fen,
        Color sideToMove,
        List<MoveResponse> moves,
        Color drawOfferedBy,
        GameResult result,
        Termination termination,
        Instant createdAt,
        Instant startedAt,
        Instant finishedAt) {

    public record MoveResponse(String uci, String san) {
    }

    public static GameResponse from(Game game) {
        return new GameResponse(
                game.getId(),
                PlayerSummary.from(game.getWhite()),
                PlayerSummary.from(game.getBlack()),
                game.getState(),
                game.getFen(),
                Fen.parse(game.getFen()).sideToMove(),
                game.getMoves().stream().map(move -> new MoveResponse(move.uci(), move.san())).toList(),
                game.getDrawOfferedBy(),
                game.getResult(),
                game.getTermination(),
                game.getCreatedAt(),
                game.getStartedAt(),
                game.getFinishedAt());
    }
}
