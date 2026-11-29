package dev.boujemaaoui.chess.gameservice.game;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Coup bien écrit mais interdit dans la position actuelle. */
public class IllegalMoveRejectedException extends ErrorResponseException {

    public IllegalMoveRejectedException(String uci) {
        super(HttpStatus.UNPROCESSABLE_CONTENT,
                ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, "Coup illégal dans la position actuelle : " + uci),
                null);
    }
}
