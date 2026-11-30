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
import dev.boujemaaoui.chess.gameservice.player.Player;
import dev.boujemaaoui.chess.gameservice.player.PlayerRepository;
import dev.boujemaaoui.chess.gameservice.player.Role;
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
    private final GameService gameService = new GameService(gameRepository, playerRepository, eventPublisher);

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
        GameResponse game = gameService.createChallenge(alice.getId(), ColorChoice.BLACK);

        assertThat(game.state()).isEqualTo(GameState.WAITING);
        assertThat(game.white()).isNull();
        assertThat(game.black().username()).isEqualTo("alice");
    }

    @Test
    void createsChallengeWithRandomColorWhenNoneIsChosen() {
        GameResponse game = gameService.createChallenge(alice.getId(), null);

        assertThat(game.white() != null ? game.white() : game.black()).extracting("username").isEqualTo("alice");
    }

    @Test
    void joiningGivesTheRemainingColorAndStartsTheGame() {
        stubGame(Game.challenge(alice, Color.WHITE, Instant.now()));

        GameResponse game = gameService.join(GAME_ID, bob.getId());

        assertThat(game.state()).isEqualTo(GameState.IN_PROGRESS);
        assertThat(game.black().username()).isEqualTo("bob");
        assertThat(game.startedAt()).isNotNull();
    }

    @Test
    void cannotJoinOwnChallenge() {
        stubGame(Game.challenge(alice, Color.WHITE, Instant.now()));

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
        stubGame(Game.challenge(alice, Color.WHITE, Instant.now()));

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

    private Game gameInProgress() {
        Game game = Game.challenge(alice, Color.WHITE, Instant.now());
        game.start(bob, Instant.now());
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
