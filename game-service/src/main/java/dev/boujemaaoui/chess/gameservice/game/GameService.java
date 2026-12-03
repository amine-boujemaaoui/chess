package dev.boujemaaoui.chess.gameservice.game;

import dev.boujemaaoui.chess.engine.Color;
import dev.boujemaaoui.chess.engine.Fen;
import dev.boujemaaoui.chess.engine.GameResult;
import dev.boujemaaoui.chess.engine.IllegalMoveException;
import dev.boujemaaoui.chess.engine.Move;
import dev.boujemaaoui.chess.engine.Position;
import dev.boujemaaoui.chess.engine.San;
import dev.boujemaaoui.chess.gameservice.common.PageResponse;
import dev.boujemaaoui.chess.gameservice.player.Player;
import dev.boujemaaoui.chess.gameservice.player.PlayerNotFoundException;
import dev.boujemaaoui.chess.gameservice.player.PlayerRepository;
import dev.boujemaaoui.chess.gameservice.rating.RatingService;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Règles de déroulement d'une partie, communes au REST et au WebSocket. Chaque changement est diffusé. */
@Service
public class GameService {

    private final GameRepository gameRepository;
    private final PlayerRepository playerRepository;
    private final RatingService ratingService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public GameService(GameRepository gameRepository, PlayerRepository playerRepository, RatingService ratingService,
            ApplicationEventPublisher eventPublisher, Clock clock) {
        this.gameRepository = gameRepository;
        this.playerRepository = playerRepository;
        this.ratingService = ratingService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    public GameResponse createChallenge(long playerId, ColorChoice colorChoice, TimeControl timeControl) {
        Player creator = findPlayer(playerId);
        Instant now = clock.instant();
        Game game = gameRepository.save(Game.challenge(creator, resolve(colorChoice), timeControl, now));
        return GameResponse.from(game, now);
    }

    /** Défis en attente d'un adversaire, du plus ancien au plus récent. */
    @Transactional(readOnly = true)
    public PageResponse<GameSummary> openChallenges(int page, int size) {
        PageRequest request = PageRequest.of(page, size, Sort.by("createdAt", "id"));
        return PageResponse.from(gameRepository.findByState(GameState.WAITING, request), GameSummary::from);
    }

    @Transactional
    public GameResponse join(long gameId, long playerId) {
        Game game = findGame(gameId);
        if (game.getState() != GameState.WAITING) {
            throw new GameConflictException("Ce défi a déjà été accepté.");
        }
        if (game.isParticipant(playerId)) {
            throw new GameConflictException("Impossible d'accepter son propre défi.");
        }
        Instant now = clock.instant();
        game.start(findPlayer(playerId), now);
        return published(game, now);
    }

    @Transactional(readOnly = true)
    public GameResponse getGame(long gameId) {
        return GameResponse.from(findGame(gameId), clock.instant());
    }

    /**
     * Joue un coup après l'avoir fait valider par le moteur : le client n'est jamais cru sur parole.
     * La partie est rejouée depuis ses coups enregistrés, ce qui donne au moteur tout l'historique
     * nécessaire à la triple répétition.
     */
    @Transactional(noRollbackFor = TimeExpiredException.class)
    public GameResponse playMove(long gameId, long playerId, String uci) {
        Instant now = clock.instant();
        Game game = findGameInProgress(gameId, playerId, now);
        var chessGame = replay(game);
        Position before = chessGame.position();
        if (game.playerOf(before.sideToMove()).getId() != playerId) {
            throw new GameConflictException("Ce n'est pas votre tour.");
        }

        Move move;
        try {
            move = Move.fromUci(uci);
            chessGame.play(move);
        } catch (IllegalMoveException e) {
            throw new IllegalMoveRejectedException(uci);
        }
        game.recordMove(new GameMove(uci, San.format(before, move), now), Fen.format(chessGame.position()));
        if (chessGame.status().isOver()) {
            finish(game, chessGame.result(), Termination.from(chessGame.status()), now);
        }
        return published(game, now);
    }

    @Transactional(noRollbackFor = TimeExpiredException.class)
    public GameResponse resign(long gameId, long playerId) {
        Instant now = clock.instant();
        Game game = findGameInProgress(gameId, playerId, now);
        GameResult result = game.colorOf(playerId) == Color.WHITE ? GameResult.BLACK_WINS : GameResult.WHITE_WINS;
        finish(game, result, Termination.RESIGNATION, now);
        return published(game, now);
    }

    /** Propose la nulle ; si l'adversaire l'avait déjà proposée, la nulle est conclue. */
    @Transactional(noRollbackFor = TimeExpiredException.class)
    public GameResponse offerDraw(long gameId, long playerId) {
        Instant now = clock.instant();
        Game game = findGameInProgress(gameId, playerId, now);
        Color color = game.colorOf(playerId);
        if (game.getDrawOfferedBy() == color) {
            throw new GameConflictException("Vous avez déjà proposé la nulle.");
        }
        if (game.getDrawOfferedBy() == color.opposite()) {
            finish(game, GameResult.DRAW, Termination.DRAW_AGREEMENT, now);
        } else {
            game.offerDraw(color);
        }
        return published(game, now);
    }

    @Transactional(noRollbackFor = TimeExpiredException.class)
    public GameResponse acceptDraw(long gameId, long playerId) {
        Instant now = clock.instant();
        Game game = findGameWithDrawOfferFromOpponent(gameId, playerId, now);
        finish(game, GameResult.DRAW, Termination.DRAW_AGREEMENT, now);
        return published(game, now);
    }

    @Transactional(noRollbackFor = TimeExpiredException.class)
    public GameResponse declineDraw(long gameId, long playerId) {
        Instant now = clock.instant();
        Game game = findGameWithDrawOfferFromOpponent(gameId, playerId, now);
        game.declineDraw();
        return published(game, now);
    }

    /**
     * Termine la partie si le joueur qui a le trait a épuisé son temps, même s'il ne joue plus ou
     * s'est déconnecté. Appelée par {@link ClockWatcher}.
     */
    @Transactional
    public void timeOut(long gameId) {
        Instant now = clock.instant();
        Game game = findGame(gameId);
        if (game.isFlagFallen(now)) {
            finishOnTime(game, now);
        }
    }

    /** Parties commencées ou terminées d'un joueur, de la plus récente à la plus ancienne. */
    @Transactional(readOnly = true)
    public PageResponse<GameSummary> history(long playerId, int page, int size) {
        findPlayer(playerId);
        PageRequest request = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return PageResponse.from(gameRepository.findHistory(playerId, request), GameSummary::from);
    }

    /** Seul point de fin de partie : le classement est mis à jour dans la même transaction que le résultat. */
    private void finish(Game game, GameResult result, Termination termination, Instant now) {
        game.finish(result, termination, now);
        ratingService.applyResult(game);
    }

    /** Perte au temps, ou nulle si l'adversaire n'a plus de quoi mater. */
    private void finishOnTime(Game game, Instant now) {
        Color loser = game.sideToMove();
        boolean opponentCanWin = Fen.parse(game.getFen()).hasMatingMaterial(loser.opposite());
        GameResult result = !opponentCanWin ? GameResult.DRAW
                : loser == Color.WHITE ? GameResult.BLACK_WINS : GameResult.WHITE_WINS;
        finish(game, result, Termination.TIMEOUT, now);
        published(game, now);
    }

    private GameResponse published(Game game, Instant now) {
        GameResponse response = GameResponse.from(game, now);
        eventPublisher.publishEvent(new GameUpdatedEvent(response));
        return response;
    }

    private static dev.boujemaaoui.chess.engine.Game replay(Game game) {
        var chessGame = new dev.boujemaaoui.chess.engine.Game();
        game.getMoves().forEach(move -> chessGame.play(Move.fromUci(move.uci())));
        return chessGame;
    }

    private static Color resolve(ColorChoice choice) {
        return switch (choice == null ? ColorChoice.RANDOM : choice) {
            case WHITE -> Color.WHITE;
            case BLACK -> Color.BLACK;
            case RANDOM -> ThreadLocalRandom.current().nextBoolean() ? Color.WHITE : Color.BLACK;
        };
    }

    /** Partie en cours d'un participant ; si le temps est écoulé, la perte au temps est enregistrée et l'action refusée. */
    private Game findGameInProgress(long gameId, long playerId, Instant now) {
        Game game = findGame(gameId);
        if (!game.isParticipant(playerId)) {
            throw new NotAParticipantException();
        }
        if (game.getState() != GameState.IN_PROGRESS) {
            throw new GameConflictException(game.getState() == GameState.WAITING
                    ? "La partie n'a pas encore commencé."
                    : "La partie est terminée.");
        }
        if (game.isFlagFallen(now)) {
            finishOnTime(game, now);
            throw new TimeExpiredException();
        }
        return game;
    }

    private Game findGameWithDrawOfferFromOpponent(long gameId, long playerId, Instant now) {
        Game game = findGameInProgress(gameId, playerId, now);
        if (game.getDrawOfferedBy() != game.colorOf(playerId).opposite()) {
            throw new GameConflictException("Votre adversaire ne propose pas la nulle.");
        }
        return game;
    }

    private Game findGame(long gameId) {
        return gameRepository.findById(gameId).orElseThrow(() -> new GameNotFoundException(gameId));
    }

    private Player findPlayer(long playerId) {
        return playerRepository.findById(playerId).orElseThrow(() -> new PlayerNotFoundException(playerId));
    }
}
