package dev.boujemaaoui.chess.gameservice.rating;

import dev.boujemaaoui.chess.gameservice.player.Player;

/** @param rank place dans le classement, à partir de 1 */
public record RankingEntry(long rank, Long playerId, String username, int rating, int gamesPlayed) {

    static RankingEntry from(long rank, Player player) {
        return new RankingEntry(rank, player.getId(), player.getUsername(), player.getRating(), player.getGamesPlayed());
    }
}
