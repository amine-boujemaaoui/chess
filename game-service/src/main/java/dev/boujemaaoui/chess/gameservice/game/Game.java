package dev.boujemaaoui.chess.gameservice.game;

import dev.boujemaaoui.chess.engine.Color;
import dev.boujemaaoui.chess.engine.Fen;
import dev.boujemaaoui.chess.engine.GameResult;
import dev.boujemaaoui.chess.gameservice.player.Player;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Partie entre deux joueurs. Elle naît comme un défi lancé par un joueur ({@link GameState#WAITING}),
 * commence quand un adversaire le rejoint, et se termine selon les règles appliquées par le moteur.
 */
@Entity
@Table(name = "game")
public class Game {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "white_id")
    private Player white;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "black_id")
    private Player black;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GameState state;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private GameResult result;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private Termination termination;

    /** Position actuelle, gardée pour l'affichage ; les coups font foi. */
    @Column(nullable = false, length = 100)
    private String fen;

    @Enumerated(EnumType.STRING)
    @Column(name = "draw_offered_by", length = 5)
    private Color drawOfferedBy;

    @ElementCollection
    @CollectionTable(name = "game_move", joinColumns = @JoinColumn(name = "game_id"))
    @OrderColumn(name = "move_index")
    private List<GameMove> moves = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Version
    private long version;

    protected Game() {
    }

    public static Game challenge(Player creator, Color creatorColor, Instant now) {
        Game game = new Game();
        if (creatorColor == Color.WHITE) {
            game.white = creator;
        } else {
            game.black = creator;
        }
        game.state = GameState.WAITING;
        game.fen = Fen.STARTING_POSITION;
        game.createdAt = now;
        return game;
    }

    /** L'adversaire prend la couleur restante et la partie commence. */
    void start(Player opponent, Instant now) {
        if (white == null) {
            white = opponent;
        } else {
            black = opponent;
        }
        state = GameState.IN_PROGRESS;
        startedAt = now;
    }

    /** Un coup fait tomber la proposition de nulle en cours. */
    void recordMove(GameMove move, String newFen) {
        moves.add(move);
        fen = newFen;
        drawOfferedBy = null;
    }

    void offerDraw(Color by) {
        drawOfferedBy = by;
    }

    void declineDraw() {
        drawOfferedBy = null;
    }

    void finish(GameResult result, Termination termination, Instant now) {
        this.result = result;
        this.termination = termination;
        state = GameState.FINISHED;
        finishedAt = now;
        drawOfferedBy = null;
    }

    /** Joueur qui a lancé le défi, seul présent tant que personne ne l'a rejoint. */
    Player creator() {
        return white != null ? white : black;
    }

    boolean isParticipant(long playerId) {
        return isPlayer(white, playerId) || isPlayer(black, playerId);
    }

    /** Couleur jouée par un participant de la partie. */
    Color colorOf(long playerId) {
        return isPlayer(white, playerId) ? Color.WHITE : Color.BLACK;
    }

    /** Joueur qui doit jouer la couleur donnée. */
    Player playerOf(Color color) {
        return color == Color.WHITE ? white : black;
    }

    private static boolean isPlayer(Player player, long playerId) {
        return player != null && player.getId() == playerId;
    }

    public Long getId() {
        return id;
    }

    public Player getWhite() {
        return white;
    }

    public Player getBlack() {
        return black;
    }

    public GameState getState() {
        return state;
    }

    public GameResult getResult() {
        return result;
    }

    public Termination getTermination() {
        return termination;
    }

    public String getFen() {
        return fen;
    }

    public Color getDrawOfferedBy() {
        return drawOfferedBy;
    }

    public List<GameMove> getMoves() {
        return Collections.unmodifiableList(moves);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }
}
