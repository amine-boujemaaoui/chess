package dev.boujemaaoui.chess.gameservice.game;

import jakarta.validation.constraints.NotNull;

/**
 * @param color couleur du créateur ; au hasard si absente
 * @param timeControl cadence de la partie, par exemple « 5+0 »
 */
public record CreateChallengeRequest(ColorChoice color, @NotNull TimeControl timeControl) {
}
