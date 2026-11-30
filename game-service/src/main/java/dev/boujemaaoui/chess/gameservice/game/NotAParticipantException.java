package dev.boujemaaoui.chess.gameservice.game;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class NotAParticipantException extends ErrorResponseException {

    public NotAParticipantException() {
        super(HttpStatus.FORBIDDEN,
                ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Seuls les deux joueurs de la partie peuvent y jouer."),
                null);
    }
}
