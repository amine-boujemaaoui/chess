package dev.boujemaaoui.chess.gameservice.game;

import jakarta.validation.Valid;
import java.security.Principal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.handler.annotation.support.MethodArgumentNotValidException;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.messaging.simp.annotation.SubscribeMapping;
import org.springframework.stereotype.Controller;
import org.springframework.web.ErrorResponseException;

/**
 * Actions sur une partie en temps réel. Le résultat n'est pas renvoyé à l'émetteur : il est diffusé
 * à tous les abonnés de la partie par {@link GameBroadcaster}. Les erreurs ne vont qu'à l'émetteur.
 */
@Controller
public class GameMessageController {

    private static final Logger LOGGER = LoggerFactory.getLogger(GameMessageController.class);

    private final GameService gameService;

    public GameMessageController(GameService gameService) {
        this.gameService = gameService;
    }

    /** État actuel, envoyé une fois à l'abonnement : un joueur qui se reconnecte reprend la partie. */
    @SubscribeMapping("/games/{gameId}")
    public GameResponse currentState(@DestinationVariable long gameId) {
        return gameService.getGame(gameId);
    }

    @MessageMapping("/games/{gameId}/moves")
    public void playMove(@DestinationVariable long gameId, @Valid @Payload PlayMoveRequest request, Principal principal) {
        gameService.playMove(gameId, playerId(principal), request.uci());
    }

    @MessageMapping("/games/{gameId}/resign")
    public void resign(@DestinationVariable long gameId, Principal principal) {
        gameService.resign(gameId, playerId(principal));
    }

    @MessageMapping("/games/{gameId}/draw/offer")
    public void offerDraw(@DestinationVariable long gameId, Principal principal) {
        gameService.offerDraw(gameId, playerId(principal));
    }

    @MessageMapping("/games/{gameId}/draw/accept")
    public void acceptDraw(@DestinationVariable long gameId, Principal principal) {
        gameService.acceptDraw(gameId, playerId(principal));
    }

    @MessageMapping("/games/{gameId}/draw/decline")
    public void declineDraw(@DestinationVariable long gameId, Principal principal) {
        gameService.declineDraw(gameId, playerId(principal));
    }

    /** Mêmes erreurs qu'en REST, au format ProblemDetail, envoyées au seul joueur concerné. */
    @MessageExceptionHandler
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ProblemDetail handleError(Exception exception) {
        return switch (exception) {
            case ErrorResponseException error -> error.getBody();
            case MethodArgumentNotValidException invalid ->
                    ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Message invalide.");
            case OptimisticLockingFailureException conflict -> ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                    "La partie a été modifiée en même temps par une autre requête. Rechargez-la puis réessayez.");
            default -> {
                LOGGER.error("Unexpected error", exception);
                yield ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur inattendue est survenue.");
            }
        };
    }

    private static long playerId(Principal principal) {
        return Long.parseLong(principal.getName());
    }
}
