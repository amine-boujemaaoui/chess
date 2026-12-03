package dev.boujemaaoui.chess.gameservice.game;

import com.fasterxml.jackson.annotation.JsonValue;
import java.time.Duration;

/** Cadence d'une partie : temps initial de chaque joueur et incrément ajouté après chacun de ses coups. */
public enum TimeControl {
    BLITZ_3_2("3+2", Duration.ofMinutes(3), Duration.ofSeconds(2)),
    BLITZ_5_0("5+0", Duration.ofMinutes(5), Duration.ZERO),
    RAPID_10_0("10+0", Duration.ofMinutes(10), Duration.ZERO),
    RAPID_15_10("15+10", Duration.ofMinutes(15), Duration.ofSeconds(10));

    private final String label;
    private final Duration initialTime;
    private final Duration increment;

    TimeControl(String label, Duration initialTime, Duration increment) {
        this.label = label;
        this.initialTime = initialTime;
        this.increment = increment;
    }

    /** Écriture habituelle, par exemple « 3+2 », utilisée aussi dans le JSON de l'API. */
    @JsonValue
    public String label() {
        return label;
    }

    public Duration initialTime() {
        return initialTime;
    }

    public Duration increment() {
        return increment;
    }
}
