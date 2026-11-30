package dev.boujemaaoui.chess.gameservice.game;

/** Publié à chaque changement d'une partie, pour la diffuser aux clients abonnés. */
public record GameUpdatedEvent(GameResponse game) {
}
