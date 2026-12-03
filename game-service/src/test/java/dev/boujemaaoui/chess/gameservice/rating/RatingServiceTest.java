package dev.boujemaaoui.chess.gameservice.rating;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.boujemaaoui.chess.engine.Color;
import dev.boujemaaoui.chess.engine.GameResult;
import dev.boujemaaoui.chess.gameservice.game.Game;
import dev.boujemaaoui.chess.gameservice.game.TimeControl;
import dev.boujemaaoui.chess.gameservice.player.Player;
import dev.boujemaaoui.chess.gameservice.player.PlayerRepository;
import dev.boujemaaoui.chess.gameservice.player.Role;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class RatingServiceTest {

    private final PlayerRepository playerRepository = mock(PlayerRepository.class);
    private final RatingService ratingService = new RatingService(playerRepository);

    private final Player alice = player(1, "alice", 1500, 0);
    private final Player bob = player(2, "bob", 1500, 50);

    @Test
    void winnerGainsAndLoserLosesPointsWithTheirOwnKFactor() {
        Game game = finishedGame(GameResult.WHITE_WINS);

        ratingService.applyResult(game);

        assertThat(alice.getRating()).isEqualTo(1520);
        assertThat(bob.getRating()).isEqualTo(1490);
        assertThat(alice.getGamesPlayed()).isEqualTo(1);
        assertThat(bob.getGamesPlayed()).isEqualTo(51);
        assertThat(game.getWhiteRatingChange()).isEqualTo(20);
        assertThat(game.getBlackRatingChange()).isEqualTo(-10);
    }

    @Test
    void drawBetweenEqualPlayersChangesNoRatingButCountsTheGame() {
        Game game = finishedGame(GameResult.DRAW);

        ratingService.applyResult(game);

        assertThat(alice.getRating()).isEqualTo(1500);
        assertThat(bob.getRating()).isEqualTo(1500);
        assertThat(alice.getGamesPlayed()).isEqualTo(1);
    }

    private Game finishedGame(GameResult result) {
        Game game = Game.challenge(alice, Color.WHITE, TimeControl.BLITZ_5_0, Instant.now());
        ReflectionTestUtils.setField(game, "black", bob);
        ReflectionTestUtils.setField(game, "result", result);
        when(playerRepository.findAllForUpdate(anyCollection())).thenReturn(List.of(alice, bob));
        return game;
    }

    private static Player player(long id, String username, int rating, int gamesPlayed) {
        Player player = new Player(username, "hash", Role.PLAYER, Instant.now());
        ReflectionTestUtils.setField(player, "id", id);
        ReflectionTestUtils.setField(player, "rating", rating);
        ReflectionTestUtils.setField(player, "gamesPlayed", gamesPlayed);
        return player;
    }
}
