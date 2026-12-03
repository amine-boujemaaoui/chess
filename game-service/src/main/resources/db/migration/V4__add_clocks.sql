ALTER TABLE game
    ADD COLUMN time_control    VARCHAR(12) CHECK (time_control IN ('BLITZ_3_2', 'BLITZ_5_0', 'RAPID_10_0', 'RAPID_15_10')),
    -- Temps restant de chaque joueur au début du tour en cours.
    ADD COLUMN white_time_ms   BIGINT,
    ADD COLUMN black_time_ms   BIGINT,
    ADD COLUMN turn_started_at TIMESTAMP WITH TIME ZONE,
    -- Instant où le joueur qui a le trait perd au temps ; vide quand aucune pendule ne tourne.
    ADD COLUMN clock_deadline  TIMESTAMP WITH TIME ZONE;

-- Parties créées avant les pendules : cadence 5+0, temps plein, pendule relancée maintenant.
UPDATE game SET time_control = 'BLITZ_5_0', white_time_ms = 300000, black_time_ms = 300000;
UPDATE game SET turn_started_at = NOW(), clock_deadline = NOW() + INTERVAL '5 minutes' WHERE state = 'IN_PROGRESS';

ALTER TABLE game
    ALTER COLUMN time_control SET NOT NULL,
    ALTER COLUMN white_time_ms SET NOT NULL,
    ALTER COLUMN black_time_ms SET NOT NULL;

CREATE INDEX game_clock_deadline ON game (clock_deadline) WHERE state = 'IN_PROGRESS';
