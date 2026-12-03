package dev.boujemaaoui.chess.gameservice.rating;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EloCalculatorTest {

    @ParameterizedTest(name = "{0} contre {1}, score {2}, {3} parties : {4}")
    @CsvSource(textBlock = """
        1500, 1500, 1.0,  0,  20
        1500, 1500, 0.0,  0, -20
        1500, 1500, 0.5,  0,   0
        1500, 1500, 1.0, 29,  20
        1500, 1500, 1.0, 30,  10
        1600, 1400, 1.0, 50,   5
        1400, 1600, 1.0, 50,  15
        1400, 1600, 0.5, 50,   5
        1600, 1400, 0.5, 50,  -5
        2000, 1000, 1.0, 50,   0
        """)
    void computesRatingChange(int rating, int opponentRating, double score, int gamesPlayed, int expectedChange) {
        assertThat(EloCalculator.ratingChange(rating, opponentRating, score, gamesPlayed)).isEqualTo(expectedChange);
    }
}
