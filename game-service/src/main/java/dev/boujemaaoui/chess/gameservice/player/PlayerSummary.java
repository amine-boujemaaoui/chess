package dev.boujemaaoui.chess.gameservice.player;

/** Joueur tel qu'il apparaît dans une partie. */
public record PlayerSummary(Long id, String username, int rating) {

    /** Renvoie {@code null} pour une place encore libre. */
    public static PlayerSummary from(Player player) {
        return player == null ? null : new PlayerSummary(player.getId(), player.getUsername(), player.getRating());
    }
}
