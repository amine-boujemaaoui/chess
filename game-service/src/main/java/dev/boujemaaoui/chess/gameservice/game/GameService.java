package dev.boujemaaoui.chess.gameservice.game;

import dev.boujemaaoui.chess.engine.Color;
import dev.boujemaaoui.chess.engine.Fen;
import dev.boujemaaoui.chess.engine.IllegalMoveException;
import dev.boujemaaoui.chess.engine.Move;
import dev.boujemaaoui.chess.engine.Position;
import dev.boujemaaoui.chess.engine.San;
import dev.boujemaaoui.chess.gameservice.player.Player;
import dev.boujemaaoui.chess.gameservice.player.PlayerNotFoundException;
import dev.boujemaaoui.chess.gameservice.player.PlayerRepository;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GameService {

    private final GameRepository gameRepository;
    private final PlayerRepository playerRepository;

    public GameService(GameRepository gameRepository, PlayerRepository playerRepository) {
        this.gameRepository = gameRepository;
        this.playerRepository = playerRepository;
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
        return GameResponse.from(game);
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
        Game game = findGame(gameId);
        if (!game.isParticipant(playerId)) {
            throw new NotAParticipantException();
        }
        if (game.getState() != GameState.IN_PROGRESS) {
            throw new GameConflictException(game.getState() == GameState.WAITING
                    ? "La partie n'a pas encore commencé."
                    : "La partie est terminée.");
        }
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
        return GameResponse.from(game);
    }

    /** Parties commencées ou terminées d'un joueur, de la plus récente à la plus ancienne. */
    @Transactional(readOnly = true)
    public PageResponse<GameSummary> history(long playerId, int page, int size) {
        findPlayer(playerId);
        PageRequest request = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return PageResponse.from(gameRepository.findHistory(playerId, request), GameSummary::from);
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

    private Game findGame(long gameId) {
        return gameRepository.findById(gameId).orElseThrow(() -> new GameNotFoundException(gameId));
    }

    private Player findPlayer(long playerId) {
        return playerRepository.findById(playerId).orElseThrow(() -> new PlayerNotFoundException(playerId));
    }
}
