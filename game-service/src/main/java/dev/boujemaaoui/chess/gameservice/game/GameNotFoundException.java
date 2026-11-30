package dev.boujemaaoui.chess.gameservice.game;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class GameNotFoundException extends ErrorResponseException {

    public GameNotFoundException(long id) {
        super(HttpStatus.NOT_FOUND, ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Partie introuvable : " + id), null);
    }
}
