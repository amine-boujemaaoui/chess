package dev.boujemaaoui.chess.gameservice.game;

/**
 * Action arrivée après l'épuisement du temps du joueur qui a le trait. La perte au temps est
 * enregistrée malgré l'exception : les méthodes concernées ne l'annulent pas à la fin de la transaction.
 */
public class TimeExpiredException extends GameConflictException {

    public TimeExpiredException() {
        super("Temps écoulé : la partie est terminée.");
    }
}
