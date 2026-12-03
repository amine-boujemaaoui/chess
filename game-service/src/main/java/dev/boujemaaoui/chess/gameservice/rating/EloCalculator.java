package dev.boujemaaoui.chess.gameservice.rating;

/** Calcul Elo : un joueur gagne d'autant plus de points que sa victoire était peu attendue. */
public final class EloCalculator {

    /** Nombre de parties pendant lesquelles un nouveau joueur a un coefficient K plus élevé. */
    static final int PROVISIONAL_GAMES = 30;

    private EloCalculator() {
    }

    /**
     * Variation de classement après une partie.
     *
     * @param score 1 pour une victoire, 0,5 pour une nulle, 0 pour une défaite
     * @param gamesPlayed parties déjà jouées avant celle-ci
     */
    public static int ratingChange(int rating, int opponentRating, double score, int gamesPlayed) {
        double expectedScore = 1 / (1 + Math.pow(10, (opponentRating - rating) / 400.0));
        return (int) Math.round(kFactor(gamesPlayed) * (score - expectedScore));
    }

    /** Un nouveau joueur rejoint plus vite son vrai niveau. */
    static int kFactor(int gamesPlayed) {
        return gamesPlayed < PROVISIONAL_GAMES ? 40 : 20;
    }
}
