package dev.boujemaaoui.chess.gameservice.game;

import dev.boujemaaoui.chess.engine.GameStatus;

/** Raison de la fin d'une partie. */
public enum Termination {
    CHECKMATE,
    STALEMATE,
    INSUFFICIENT_MATERIAL,
    FIFTY_MOVE_RULE,
    THREEFOLD_REPETITION,
    RESIGNATION,
    DRAW_AGREEMENT,
    TIMEOUT;

    /** Fin de partie prévue par les règles, détectée par le moteur. */
    public static Termination from(GameStatus status) {
        return valueOf(status.name());
    }
}
