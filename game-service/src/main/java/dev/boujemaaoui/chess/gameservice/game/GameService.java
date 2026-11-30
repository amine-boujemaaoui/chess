package dev.boujemaaoui.chess.gameservice.game;

import dev.boujemaaoui.chess.engine.Color;
import dev.boujemaaoui.chess.engine.Fen;
import dev.boujemaaoui.chess.engine.GameResult;
import dev.boujemaaoui.chess.engine.IllegalMoveException;
import dev.boujemaaoui.chess.engine.Move;
import dev.boujemaaoui.chess.engine.Position;
import dev.boujemaaoui.chess.engine.San;
import dev.boujemaaoui.chess.gameservice.player.Player;
import dev.boujemaaoui.chess.gameservice.player.PlayerNotFoundException;
import dev.boujemaaoui.chess.gameservice.player.PlayerRepository;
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
    private final ApplicationEventPublisher eventPublisher;

    public GameService(
            GameRepository gameRepository, PlayerRepository playerRepository, ApplicationEventPublisher eventPublisher) {
        this.gameRepository = gameRepository;
        this.playerRepository = playerRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public GameResponse createChallenge(long playerId, ColorChoice colorChoice) {
        Player creator = findPlayer(playerId);
        Game game = gameRepository.save(Game.challenge(creator, resolve(colorChoice), Instant.now()));
        return GameResponse.from(game);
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
        game.start(findPlayer(playerId), Instant.now());
        return published(game);
    }

    @Transactional(readOnly = true)
    public GameResponse getGame(long gameId) {
        return GameResponse.from(findGame(gameId));
    }

    /**
     * Joue un coup après l'avoir fait valider par le moteur : le client n'est jamais cru sur parole.
     * La partie est rejouée depuis ses coups enregistrés, ce qui donne au moteur tout l'historique
     * nécessaire à la triple répétition.
     */
    @Transactional
    public GameResponse playMove(long gameId, long playerId, String uci) {
        Game game = findGameInProgress(gameId, playerId);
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
        Instant now = Instant.now();
        game.recordMove(new GameMove(uci, San.format(before, move), now), Fen.format(chessGame.position()));
        if (chessGame.status().isOver()) {
            game.finish(chessGame.result(), Termination.from(chessGame.status()), now);
        }
        return published(game);
    }

    @Transactional
    public GameResponse resign(long gameId, long playerId) {
        Game game = findGameInProgress(gameId, playerId);
        GameResult result = game.colorOf(playerId) == Color.WHITE ? GameResult.BLACK_WINS : GameResult.WHITE_WINS;
        game.finish(result, Termination.RESIGNATION, Instant.now());
        return published(game);
    }

    /** Propose la nulle ; si l'adversaire l'avait déjà proposée, la nulle est conclue. */
    @Transactional
    public GameResponse offerDraw(long gameId, long playerId) {
        Game game = findGameInProgress(gameId, playerId);
        Color color = game.colorOf(playerId);
        if (game.getDrawOfferedBy() == color) {
            throw new GameConflictException("Vous avez déjà proposé la nulle.");
        }
        if (game.getDrawOfferedBy() == color.opposite()) {
            game.finish(GameResult.DRAW, Termination.DRAW_AGREEMENT, Instant.now());
        } else {
            game.offerDraw(color);
        }
        return published(game);
    }

    @Transactional
    public GameResponse acceptDraw(long gameId, long playerId) {
        Game game = findGameWithDrawOfferFromOpponent(gameId, playerId);
        game.finish(GameResult.DRAW, Termination.DRAW_AGREEMENT, Instant.now());
        return published(game);
    }

    @Transactional
    public GameResponse declineDraw(long gameId, long playerId) {
        Game game = findGameWithDrawOfferFromOpponent(gameId, playerId);
        game.declineDraw();
        return published(game);
    }

    /** Parties commencées ou terminées d'un joueur, de la plus récente à la plus ancienne. */
    @Transactional(readOnly = true)
    public PageResponse<GameSummary> history(long playerId, int page, int size) {
        findPlayer(playerId);
        PageRequest request = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return PageResponse.from(gameRepository.findHistory(playerId, request), GameSummary::from);
    }

    private GameResponse published(Game game) {
        GameResponse response = GameResponse.from(game);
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

    private Game findGameInProgress(long gameId, long playerId) {
        Game game = findGame(gameId);
        if (!game.isParticipant(playerId)) {
            throw new NotAParticipantException();
        }
        if (game.getState() != GameState.IN_PROGRESS) {
            throw new GameConflictException(game.getState() == GameState.WAITING
                    ? "La partie n'a pas encore commencé."
                    : "La partie est terminée.");
        }
        return game;
    }

    private Game findGameWithDrawOfferFromOpponent(long gameId, long playerId) {
        Game game = findGameInProgress(gameId, playerId);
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
