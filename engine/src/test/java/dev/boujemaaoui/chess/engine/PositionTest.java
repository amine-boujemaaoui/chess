package dev.boujemaaoui.chess.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PositionTest {

    @ParameterizedTest(name = "{1}")
    @CsvSource(delimiter = ';', textBlock = """
        # coup simple : le compteur de demi-coups augmente
        rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1; g1f3; rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1
        # avance double : case de prise en passant
        rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1; e2e4; rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1
        # coup des noirs : le numéro de coup augmente, la case de prise en passant disparaît
        rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1; g8f6; rnbqkb1r/pppppppp/5n2/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 1 2
        # prise : le compteur de demi-coups revient à zéro
        4k3/8/8/3p4/8/8/8/3RK3 w - - 5 10; d1d5; 4k3/8/8/3R4/8/8/8/4K3 b - - 0 10
        # prise en passant : le pion pris disparaît
        4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1; e5d6; 4k3/8/3P4/8/8/8/8/4K3 b - - 0 1
        # petit roque des blancs
        r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1; e1g1; r3k2r/8/8/8/8/8/8/R4RK1 b kq - 1 1
        # grand roque des noirs
        r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1; e8c8; 2kr3r/8/8/8/8/8/8/R3K2R w KQ - 1 2
        # déplacer une tour retire le roque de son côté
        r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1; a1a2; r3k2r/8/8/8/8/8/R7/4K2R b Kkq - 1 1
        # prendre une tour retire le roque adverse de ce côté
        r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1; h1h8; r3k2R/8/8/8/8/8/8/R3K3 b Qq - 0 1
        # promotion
        4k3/P7/8/8/8/8/8/4K3 w - - 0 1; a7a8q; Q3k3/8/8/8/8/8/8/4K3 b - - 0 1
        """)
    void playsMove(String fen, String uci, String expectedFen) {
        assertThat(Fen.format(Fen.parse(fen).play(Move.fromUci(uci)))).isEqualTo(expectedFen);
    }

    @ParameterizedTest(name = "{0} : {1} -> {2}")
    @CsvSource(delimiter = ';', textBlock = """
        4k3/8/8/8/8/8/8/4K3 w - - 0 1;    WHITE; false
        4k3/8/8/8/8/8/8/3NK3 w - - 0 1;   WHITE; false
        4k3/8/8/8/8/8/8/3BK3 w - - 0 1;   WHITE; false
        4k3/4p3/8/8/8/8/8/3NK3 w - - 0 1; WHITE; true
        4k3/8/8/8/8/8/8/2NNK3 w - - 0 1;  WHITE; true
        4k3/8/8/8/8/8/4P3/4K3 w - - 0 1;  WHITE; true
        4k3/8/8/8/8/8/8/3RK3 w - - 0 1;   WHITE; true
        4k3/8/8/8/8/8/8/3RK3 w - - 0 1;   BLACK; false
        """)
    void knowsWhetherASideCanStillCheckmate(String fen, Color color, boolean expected) {
        assertThat(Fen.parse(fen).hasMatingMaterial(color)).isEqualTo(expected);
    }

    @Test
    void leavesOriginalPositionUnchanged() {
        Position position = Fen.parse(Fen.STARTING_POSITION);

        position.play(Move.fromUci("e2e4"));

        assertThat(Fen.format(position)).isEqualTo(Fen.STARTING_POSITION);
    }

    @Test
    void rejectsMoveFromEmptySquare() {
        Position position = Fen.parse(Fen.STARTING_POSITION);

        assertThatIllegalArgumentException().isThrownBy(() -> position.play(Move.fromUci("e4e5")));
    }
}
