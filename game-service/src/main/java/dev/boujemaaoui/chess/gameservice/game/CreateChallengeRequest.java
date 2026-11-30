package dev.boujemaaoui.chess.gameservice.game;

/** @param color couleur du créateur ; au hasard si absente */
public record CreateChallengeRequest(ColorChoice color) {
}
