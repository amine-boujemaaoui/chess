package dev.boujemaaoui.chess.gameservice.game;

/** Cycle de vie d'une partie : défi en attente d'un adversaire, partie en cours, partie terminée. */
public enum GameState {
    WAITING,
    IN_PROGRESS,
    FINISHED
}
