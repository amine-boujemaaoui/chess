ALTER TABLE player
    ADD COLUMN rating       INT NOT NULL DEFAULT 1500,
    ADD COLUMN games_played INT NOT NULL DEFAULT 0;

-- Variation de classement de chaque joueur, enregistrée à la fin de la partie.
ALTER TABLE game
    ADD COLUMN white_rating_change INT,
    ADD COLUMN black_rating_change INT;

CREATE INDEX player_ranking ON player (rating DESC, id) WHERE games_played > 0;
