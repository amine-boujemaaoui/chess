CREATE TABLE game (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    white_id    BIGINT REFERENCES player (id),
    black_id    BIGINT REFERENCES player (id),
    state       VARCHAR(20)              NOT NULL CHECK (state IN ('WAITING', 'IN_PROGRESS', 'FINISHED')),
    result      VARCHAR(10) CHECK (result IN ('WHITE_WINS', 'BLACK_WINS', 'DRAW')),
    termination VARCHAR(30),
    fen         VARCHAR(100)             NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    started_at  TIMESTAMP WITH TIME ZONE,
    finished_at TIMESTAMP WITH TIME ZONE,
    -- Verrou optimiste : deux coups joués en même temps ne peuvent pas être acceptés tous les deux.
    version     BIGINT                   NOT NULL,
    CHECK (white_id IS NOT NULL OR black_id IS NOT NULL)
);

CREATE INDEX game_white_id ON game (white_id);
CREATE INDEX game_black_id ON game (black_id);
CREATE INDEX game_state_created_at ON game (state, created_at);

CREATE TABLE game_move (
    game_id    BIGINT                   NOT NULL REFERENCES game (id),
    -- 0 pour le premier coup des blancs, 1 pour la réponse des noirs, etc.
    move_index INT                      NOT NULL,
    uci        VARCHAR(5)               NOT NULL,
    san        VARCHAR(10)              NOT NULL,
    played_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (game_id, move_index)
);
