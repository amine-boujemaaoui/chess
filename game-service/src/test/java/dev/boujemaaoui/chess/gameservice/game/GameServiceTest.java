package dev.boujemaaoui.chess.gameservice.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.boujemaaoui.chess.engine.Color;
import dev.boujemaaoui.chess.engine.GameResult;
import dev.boujemaaoui.chess.gameservice.MutableClock;
import dev.boujemaaoui.chess.gameservice.player.Player;
import dev.boujemaaoui.chess.gameservice.player.PlayerRepository;
import dev.boujemaaoui.chess.gameservice.player.Role;
import dev.boujemaaoui.chess.gameservice.rating.RatingService;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

class GameServiceTest {

    private static final long GAME_ID = 10;

    private final GameRepository gameRepository = mock(GameRepository.class);
    private final PlayerRepository playerRepository = mock(PlayerRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-01T10:00:00Z"));
    private final RatingService ratingService = mock(RatingService.class);
    private final GameService gameService =
            new GameService(gameRepository, playerRepository, ratingService, eventPublisher, clock);

    private final Player alice = player(1, "alice");
    private final Player bob = player(2, "bob");
    private final Player carol = player(3, "carol");

    @BeforeEach
    void setUp() {
        for (Player player : new Player[] {alice, bob, carol}) {
            when(playerRepository.findById(player.getId())).thenReturn(Optional.of(player));
        }
        when(gameRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsChallengeWithTheChosenColor() {
        GameResponse game = gameService.createChallenge(alice.getId(), ColorChoice.BLACK, TimeControl.BLITZ_5_0);

        assertThat(game.state()).isEqualTo(GameState.WAITING);
        assertThat(game.white()).isNull();
        assertThat(game.black().username()).isEqualTo("alice");
    }

    @Test
    void createsChallengeWithRandomColorWhenNoneIsChosen() {
        GameResponse game = gameService.createChallenge(alice.getId(), null, TimeControl.BLITZ_5_0);

        assertThat(game.white() != null ? game.white() : game.black()).extracting("username").isEqualTo("alice");
    }

    @Test
    void joiningGivesTheRemainingColorAndStartsTheGame() {
        stubGame(Game.challenge(alice, Color.WHITE, TimeControl.BLITZ_3_2, clock.instant()));

        GameResponse game = gameService.join(GAME_ID, bob.getId());

        assertThat(game.state()).isEqualTo(GameState.IN_PROGRESS);
        assertThat(game.black().username()).isEqualTo("bob");
        assertThat(game.startedAt()).isNotNull();
    }

    @Test
    void cannotJoinOwnChallenge() {
        stubGame(Game.challenge(alice, Color.WHITE, TimeControl.BLITZ_3_2, clock.instant()));

        assertThatExceptionOfType(GameConflictException.class).isThrownBy(() -> gameService.join(GAME_ID, alice.getId()));
    }

    @Test
    void cannotJoinAChallengeAlreadyAccepted() {
        stubGame(gameInProgress());

        assertThatExceptionOfType(GameConflictException.class).isThrownBy(() -> gameService.join(GAME_ID, carol.getId()));
    }

    @Test
    void recordsALegalMoveInBothNotations() {
        stubGame(gameInProgress());

        GameResponse game = gameService.playMove(GAME_ID, alice.getId(), "g1f3");

        assertThat(game.moves()).containsExactly(new GameResponse.MoveResponse("g1f3", "Nf3"));
        assertThat(game.fen()).isEqualTo("rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1");
        assertThat(game.sideToMove()).isEqualTo(Color.BLACK);
    }

    @Test
    void rejectsMoveFromSomeoneOutsideTheGame() {
        stubGame(gameInProgress());

        assertThatExceptionOfType(NotAParticipantException.class)
                .isThrownBy(() -> gameService.playMove(GAME_ID, carol.getId(), "e2e4"));
    }

    @Test
    void rejectsMoveWhenItIsNotThePlayersTurn() {
        stubGame(gameInProgress());

        assertThatExceptionOfType(GameConflictException.class)
                .isThrownBy(() -> gameService.playMove(GAME_ID, bob.getId(), "e7e5"));
    }

    @Test
    void rejectsIllegalMove() {
        stubGame(gameInProgress());

        assertThatExceptionOfType(IllegalMoveRejectedException.class)
                .isThrownBy(() -> gameService.playMove(GAME_ID, alice.getId(), "e2e5"));
    }

    @Test
    void rejectsMoveBeforeTheGameStarts() {
        stubGame(Game.challenge(alice, Color.WHITE, TimeControl.BLITZ_3_2, clock.instant()));

        assertThatExceptionOfType(GameConflictException.class)
                .isThrownBy(() -> gameService.playMove(GAME_ID, alice.getId(), "e2e4"));
    }

    @Test
    void checkmateFinishesTheGame() {
        stubGame(gameInProgress());

        gameService.playMove(GAME_ID, alice.getId(), "f2f3");
        gameService.playMove(GAME_ID, bob.getId(), "e7e5");
        gameService.playMove(GAME_ID, alice.getId(), "g2g4");
        GameResponse game = gameService.playMove(GAME_ID, bob.getId(), "d8h4");

        assertThat(game.state()).isEqualTo(GameState.FINISHED);
        assertThat(game.result()).isEqualTo(GameResult.BLACK_WINS);
        assertThat(game.termination()).isEqualTo(Termination.CHECKMATE);
        assertThat(game.moves()).extracting(GameResponse.MoveResponse::san).containsExactly("f3", "e5", "g4", "Qh4#");
        assertThatExceptionOfType(GameConflictException.class)
                .isThrownBy(() -> gameService.playMove(GAME_ID, alice.getId(), "e1f2"));
    }

    @Test
    void everyEndOfGameUpdatesTheRatings() {
        Game mated = gameInProgress();
        stubGame(mated);
        for (String[] move : new String[][] {{"1", "f2f3"}, {"2", "e7e5"}, {"1", "g2g4"}, {"2", "d8h4"}}) {
            gameService.playMove(GAME_ID, Long.parseLong(move[0]), move[1]);
        }
        verify(ratingService).applyResult(mated);

        Game resigned = gameInProgress();
        stubGame(resigned);
        gameService.resign(GAME_ID, bob.getId());
        verify(ratingService).applyResult(resigned);

        Game timedOut = gameInProgress();
        stubGame(timedOut);
        clock.advance(Duration.ofMinutes(4));
        gameService.timeOut(GAME_ID);
        verify(ratingService).applyResult(timedOut);
    }

    @Test
    void movesThatDoNotEndTheGameLeaveRatingsAlone() {
        stubGame(gameInProgress());

        gameService.playMove(GAME_ID, alice.getId(), "e2e4");
        gameService.offerDraw(GAME_ID, bob.getId());

        verify(ratingService, never()).applyResult(any());
    }

    @Test
    void publishesEveryChangeToBroadcastIt() {
        stubGame(gameInProgress());

        GameResponse game = gameService.playMove(GAME_ID, alice.getId(), "e2e4");

        verify(eventPublisher).publishEvent(new GameUpdatedEvent(game));
    }

    @Test
    void rejectedMoveIsNotPublished() {
        stubGame(gameInProgress());

        assertThatExceptionOfType(IllegalMoveRejectedException.class)
                .isThrownBy(() -> gameService.playMove(GAME_ID, alice.getId(), "e2e5"));
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void resigningGivesTheWinToTheOpponent() {
        stubGame(gameInProgress());

        GameResponse game = gameService.resign(GAME_ID, alice.getId());

        assertThat(game.state()).isEqualTo(GameState.FINISHED);
        assertThat(game.result()).isEqualTo(GameResult.BLACK_WINS);
        assertThat(game.termination()).isEqualTo(Termination.RESIGNATION);
    }

    @Test
    void acceptedDrawOfferEndsTheGame() {
        stubGame(gameInProgress());

        assertThat(gameService.offerDraw(GAME_ID, alice.getId()).drawOfferedBy()).isEqualTo(Color.WHITE);
        GameResponse game = gameService.acceptDraw(GAME_ID, bob.getId());

        assertThat(game.result()).isEqualTo(GameResult.DRAW);
        assertThat(game.termination()).isEqualTo(Termination.DRAW_AGREEMENT);
        assertThat(game.drawOfferedBy()).isNull();
    }

    @Test
    void offeringADrawAlreadyOfferedByTheOpponentAgreesToIt() {
        stubGame(gameInProgress());
        gameService.offerDraw(GAME_ID, alice.getId());

        assertThat(gameService.offerDraw(GAME_ID, bob.getId()).termination()).isEqualTo(Termination.DRAW_AGREEMENT);
    }

    @Test
    void declinedDrawOfferIsWithdrawn() {
        stubGame(gameInProgress());
        gameService.offerDraw(GAME_ID, alice.getId());

        GameResponse game = gameService.declineDraw(GAME_ID, bob.getId());

        assertThat(game.state()).isEqualTo(GameState.IN_PROGRESS);
        assertThat(game.drawOfferedBy()).isNull();
    }

    @Test
    void cannotAcceptOwnDrawOfferOrOfferTwice() {
        stubGame(gameInProgress());
        gameService.offerDraw(GAME_ID, alice.getId());

        assertThatExceptionOfType(GameConflictException.class).isThrownBy(() -> gameService.acceptDraw(GAME_ID, alice.getId()));
        assertThatExceptionOfType(GameConflictException.class).isThrownBy(() -> gameService.offerDraw(GAME_ID, alice.getId()));
    }

    @Test
    void aMoveWithdrawsThePendingDrawOffer() {
        stubGame(gameInProgress());
        gameService.offerDraw(GAME_ID, bob.getId());

        GameResponse game = gameService.playMove(GAME_ID, alice.getId(), "e2e4");

        assertThat(game.drawOfferedBy()).isNull();
        assertThatExceptionOfType(GameConflictException.class).isThrownBy(() -> gameService.acceptDraw(GAME_ID, alice.getId()));
    }

    @Test
    void moveDeductsTheElapsedTimeAndAddsTheIncrement() {
        stubGame(gameInProgress());
        clock.advance(Duration.ofSeconds(10));

        GameResponse afterMove = gameService.playMove(GAME_ID, alice.getId(), "e2e4");
        clock.advance(Duration.ofSeconds(5));
        GameResponse fiveSecondsLater = gameService.getGame(GAME_ID);

        assertThat(afterMove.whiteTimeMs()).isEqualTo(180_000 - 10_000 + 2_000);
        assertThat(afterMove.blackTimeMs()).isEqualTo(180_000);
        assertThat(fiveSecondsLater.whiteTimeMs()).isEqualTo(172_000);
        assertThat(fiveSecondsLater.blackTimeMs()).isEqualTo(175_000);
    }

    @Test
    void moveAfterTheDeadlineIsRefusedAndTheGameIsLostOnTime() {
        stubGame(gameInProgress());
        clock.advance(Duration.ofSeconds(181));

        assertThatExceptionOfType(TimeExpiredException.class)
                .isThrownBy(() -> gameService.playMove(GAME_ID, alice.getId(), "e2e4"));

        GameResponse game = gameService.getGame(GAME_ID);
        assertThat(game.state()).isEqualTo(GameState.FINISHED);
        assertThat(game.termination()).isEqualTo(Termination.TIMEOUT);
        assertThat(game.result()).isEqualTo(GameResult.BLACK_WINS);
        assertThat(game.whiteTimeMs()).isZero();
        assertThat(game.moves()).isEmpty();
        verify(eventPublisher).publishEvent(any(GameUpdatedEvent.class));
    }

    @Test
    void runningOutOfTimeAgainstABareKingIsADraw() {
        Game game = gameInProgress();
        ReflectionTestUtils.setField(game, "fen", "4k3/8/8/8/8/8/8/Q3K3 w - - 0 40");
        stubGame(game);
        clock.advance(Duration.ofMinutes(4));

        gameService.timeOut(GAME_ID);

        assertThat(game.getResult()).isEqualTo(GameResult.DRAW);
        assertThat(game.getTermination()).isEqualTo(Termination.TIMEOUT);
    }

    @Test
    void timeOutLeavesTheGameAloneBeforeTheDeadline() {
        Game game = gameInProgress();
        stubGame(game);
        clock.advance(Duration.ofSeconds(179));

        gameService.timeOut(GAME_ID);

        assertThat(game.getState()).isEqualTo(GameState.IN_PROGRESS);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void timeOutFinishesTheGameOfAnAbsentPlayer() {
        Game game = gameInProgress();
        stubGame(game);
        gameService.playMove(GAME_ID, alice.getId(), "e2e4");
        clock.advance(Duration.ofSeconds(180));

        gameService.timeOut(GAME_ID);

        assertThat(game.getState()).isEqualTo(GameState.FINISHED);
        assertThat(game.getResult()).isEqualTo(GameResult.WHITE_WINS);
        assertThat(game.getTermination()).isEqualTo(Termination.TIMEOUT);
    }

    @Test
    void clocksStopWhenTheGameEnds() {
        stubGame(gameInProgress());
        clock.advance(Duration.ofSeconds(10));
        gameService.resign(GAME_ID, alice.getId());
        clock.advance(Duration.ofMinutes(10));

        GameResponse game = gameService.getGame(GAME_ID);

        assertThat(game.whiteTimeMs()).isEqualTo(170_000);
        assertThat(game.blackTimeMs()).isEqualTo(180_000);
    }

    private Game gameInProgress() {
        Game game = Game.challenge(alice, Color.WHITE, TimeControl.BLITZ_3_2, clock.instant());
        game.start(bob, clock.instant());
        return game;
    }

    private void stubGame(Game game) {
        when(gameRepository.findById(GAME_ID)).thenReturn(Optional.of(game));
    }

    private static Player player(long id, String username) {
        Player player = new Player(username, "hash", Role.PLAYER, Instant.now());
        ReflectionTestUtils.setField(player, "id", id);
        return player;
    }
}
