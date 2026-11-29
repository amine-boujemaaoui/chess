package dev.boujemaaoui.chess.gameservice.game;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Instant;

/** Coup enregistré, en notation UCI et SAN. */
@Embeddable
public record GameMove(
        @Column(nullable = false, length = 5) String uci,
        @Column(nullable = false, length = 10) String san,
        @Column(name = "played_at", nullable = false) Instant playedAt) {
}
