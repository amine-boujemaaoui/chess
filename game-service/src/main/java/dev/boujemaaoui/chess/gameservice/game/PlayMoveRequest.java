package dev.boujemaaoui.chess.gameservice.game;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** @param uci coup en notation UCI, par exemple « e2e4 » ou « e7e8q » */
public record PlayMoveRequest(
        @NotNull
        @Pattern(regexp = "[a-h][1-8][a-h][1-8][qrbn]?", message = "doit être un coup en notation UCI, par exemple e2e4")
        String uci) {
}
