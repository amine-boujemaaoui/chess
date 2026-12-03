package dev.boujemaaoui.chess.gameservice.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.jayway.jsonpath.JsonPath;
import dev.boujemaaoui.chess.engine.Color;
import dev.boujemaaoui.chess.gameservice.TestcontainersConfiguration;
import dev.boujemaaoui.chess.gameservice.auth.TokenService;
import dev.boujemaaoui.chess.gameservice.player.Player;
import dev.boujemaaoui.chess.gameservice.player.PlayerRepository;
import dev.boujemaaoui.chess.gameservice.player.Role;
import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class GameIntegrationTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private GameRepository gameRepository;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private Player alice;
    private Player bob;

    @BeforeEach
    void setUp() {
        gameRepository.deleteAll();
        playerRepository.deleteAll();
        alice = playerRepository.save(new Player("alice", "hash", Role.PLAYER, Instant.now()));
        bob = playerRepository.save(new Player("bob", "hash", Role.PLAYER, Instant.now()));
    }

    @Test
    void playsAGameFromChallengeToCheckmate() {
        MvcTestResult challenge = post(alice, "/api/games", "{\"color\": \"WHITE\", \"timeControl\": \"5+0\"}");
        assertThat(challenge).hasStatus(HttpStatus.CREATED);
        long gameId = ((Number) JsonPath.read(body(challenge), "$.id")).longValue();

        assertThat(get(bob, "/api/games/open")).bodyJson().extractingPath("$.content[*].id").asArray().containsExactly((int) gameId);

        assertThat(post(bob, "/api/games/" + gameId + "/join", null))
                .hasStatusOk()
                .bodyJson().extractingPath("$.state").isEqualTo("IN_PROGRESS");
        assertThat(get(bob, "/api/games/open")).bodyJson().extractingPath("$.totalElements").isEqualTo(0);

        move(alice, gameId, "f2f3");
        move(bob, gameId, "e7e5");
        move(alice, gameId, "g2g4");
        MvcTestResult mate = move(bob, gameId, "d8h4");

        assertThat(mate).hasStatusOk();
        assertThat(mate).bodyJson().extractingPath("$.state").isEqualTo("FINISHED");
        assertThat(mate).bodyJson().extractingPath("$.result").isEqualTo("BLACK_WINS");
        assertThat(mate).bodyJson().extractingPath("$.termination").isEqualTo("CHECKMATE");

        assertThat(get(alice, "/api/games/" + gameId))
                .bodyJson().extractingPath("$.moves[*].san").asArray().containsExactly("f3", "e5", "g4", "Qh4#");
        assertThat(get(bob, "/api/players/" + alice.getId() + "/games"))
                .bodyJson().extractingPath("$.content[0].id").isEqualTo((int) gameId);
    }

    @Test
    void finishedGameUpdatesRatingsAndRanking() {
        playerRepository.save(new Player("carol", "hash", Role.PLAYER, Instant.now()));
        long gameId = startedGame();
        move(alice, gameId, "e2e4");
        post(bob, "/api/games/" + gameId + "/resign", null);

        assertThat(get(alice, "/api/games/" + gameId)).bodyJson().extractingPath("$.whiteRatingChange").isEqualTo(20);
        assertThat(get(alice, "/api/games/" + gameId)).bodyJson().extractingPath("$.blackRatingChange").isEqualTo(-20);
        assertThat(get(alice, "/api/players/me")).bodyJson().extractingPath("$.rating").isEqualTo(1520);

        MvcTestResult ranking = get(alice, "/api/players/ranking");
        assertThat(ranking).bodyJson().extractingPath("$.content[*].username").asArray().containsExactly("alice", "bob");
        assertThat(ranking).bodyJson().extractingPath("$.content[*].rank").asArray().containsExactly(1, 2);
        assertThat(ranking).bodyJson().extractingPath("$.content[*].rating").asArray().containsExactly(1520, 1480);
    }

    @Test
    void rejectsInvalidMoves() {
        long gameId = startedGame();

        assertThat(move(alice, gameId, "e2-e4")).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(move(alice, gameId, "e2e5")).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(move(bob, gameId, "e7e5")).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void challengeRequiresAKnownTimeControl() {
        assertThat(post(alice, "/api/games", "{\"color\": \"WHITE\"}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post(alice, "/api/games", "{\"timeControl\": \"1+0\"}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post(alice, "/api/games", "{\"timeControl\": \"15+10\"}"))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().extractingPath("$.whiteTimeMs").isEqualTo(900_000);
    }

    @Test
    void lateMoveIsRefusedButTheLossOnTimeIsRecorded() {
        long gameId = expiredGame();

        assertThat(move(alice, gameId, "e2e4")).hasStatus(HttpStatus.CONFLICT);

        assertThat(get(alice, "/api/games/" + gameId)).bodyJson().extractingPath("$.termination").isEqualTo("TIMEOUT");
    }

    @Test
    void serverDetectsTheLossOnTimeOfAnAbsentPlayer() throws InterruptedException {
        long gameId = expiredGame();

        // Aucune requête sur la partie : seule la surveillance des pendules peut la terminer.
        GameState state = GameState.IN_PROGRESS;
        for (int attempt = 0; attempt < 50 && state != GameState.FINISHED; attempt++) {
            Thread.sleep(100);
            state = gameRepository.findById(gameId).orElseThrow().getState();
        }

        assertThat(state).isEqualTo(GameState.FINISHED);
        assertThat(get(alice, "/api/games/" + gameId))
                .bodyJson().extractingPath("$.result").isEqualTo("BLACK_WINS");
    }

    @Test
    void unknownGameAndPlayerReturnNotFound() {
        assertThat(get(alice, "/api/games/999999")).hasStatus(HttpStatus.NOT_FOUND).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(get(alice, "/api/players/999999/games")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void rejectsOutOfRangePagination() {
        assertThat(get(alice, "/api/games/open?size=1000")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void gamesRequireAuthentication() {
        assertThat(mvc.get().uri("/api/games/open")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void concurrentUpdatesOfTheSameGameAreNotBothAccepted() {
        Player carol = playerRepository.save(new Player("carol", "hash", Role.PLAYER, Instant.now()));
        long gameId = gameRepository.save(Game.challenge(alice, Color.WHITE, TimeControl.BLITZ_5_0, Instant.now())).getId();
        // Deux requêtes lisent la même version de la partie, puis l'enregistrent l'une après l'autre.
        Game readByBob = readDetached(gameId);
        Game readByCarol = readDetached(gameId);

        readByBob.start(bob, Instant.now());
        gameRepository.save(readByBob);
        readByCarol.start(carol, Instant.now());

        assertThatExceptionOfType(ObjectOptimisticLockingFailureException.class)
                .isThrownBy(() -> gameRepository.save(readByCarol));
        assertThat(get(alice, "/api/games/" + gameId)).bodyJson().extractingPath("$.black.username").isEqualTo("bob");
    }

    /** Lit la partie dans sa propre transaction, coups compris, comme le ferait une requête. */
    private Game readDetached(long gameId) {
        return transactionTemplate.execute(status -> {
            Game game = gameRepository.findById(gameId).orElseThrow();
            game.getMoves().size();
            return game;
        });
    }

    /** Partie en 5+0 commencée il y a dix minutes, sans aucun coup : les blancs ont dépassé leur temps. */
    private long expiredGame() {
        Instant tenMinutesAgo = Instant.now().minus(Duration.ofMinutes(10));
        Game game = Game.challenge(alice, Color.WHITE, TimeControl.BLITZ_5_0, tenMinutesAgo);
        game.start(bob, tenMinutesAgo);
        return gameRepository.save(game).getId();
    }

    private long startedGame() {
        Game game = Game.challenge(alice, Color.WHITE, TimeControl.BLITZ_5_0, Instant.now());
        game.start(bob, Instant.now());
        return gameRepository.save(game).getId();
    }

    private MvcTestResult move(Player player, long gameId, String uci) {
        return post(player, "/api/games/" + gameId + "/moves", "{\"uci\": \"" + uci + "\"}");
    }

    private MvcTestResult post(Player player, String uri, String json) {
        var request = mvc.post().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(player));
        if (json != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return request.exchange();
    }

    private MvcTestResult get(Player player, String uri) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(player)).exchange();
    }

    private String bearer(Player player) {
        return "Bearer " + tokenService.issue(player).accessToken();
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
