package dev.boujemaaoui.chess.gameservice.game;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Action impossible dans l'état actuel de la partie : défi déjà pris, partie terminée, pas son tour… */
public class GameConflictException extends ErrorResponseException {

    public GameConflictException(String detail) {
        super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
    }
}
