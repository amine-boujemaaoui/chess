package dev.boujemaaoui.chess.gameservice.game;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import dev.boujemaaoui.chess.engine.Color;
import dev.boujemaaoui.chess.engine.GameResult;
import dev.boujemaaoui.chess.gameservice.TestcontainersConfiguration;
import dev.boujemaaoui.chess.gameservice.auth.TokenService;
import dev.boujemaaoui.chess.gameservice.player.Player;
import dev.boujemaaoui.chess.gameservice.player.PlayerRepository;
import dev.boujemaaoui.chess.gameservice.player.Role;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.LinkedBlockingQueue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** Partie jouée de bout en bout par deux clients STOMP réels, connectés au serveur démarré. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class GameWebSocketEndToEndTest {

    @LocalServerPort
    private int port;

    @Autowired
    private GameRepository gameRepository;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private TokenService tokenService;

    private final WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
    private Player alice;
    private Player bob;
    private long gameId;

    @BeforeEach
    void setUp() {
        stompClient.setMessageConverter(new JacksonJsonMessageConverter());
        gameRepository.deleteAll();
        playerRepository.deleteAll();
        alice = playerRepository.save(new Player("alice", "hash", Role.PLAYER, Instant.now()));
        bob = playerRepository.save(new Player("bob", "hash", Role.PLAYER, Instant.now()));
        Game game = Game.challenge(alice, Color.WHITE, TimeControl.BLITZ_5_0, Instant.now());
        game.start(bob, Instant.now());
        gameId = gameRepository.save(game).getId();
    }

    @AfterEach
    void tearDown() {
        stompClient.stop();
    }

    @Test
    void playersPlayAGameToCheckmateInRealTime() throws Exception {
        StompSession aliceSession = connect(alice);
        StompSession bobSession = connect(bob);
        BlockingQueue<GameResponse> aliceUpdates = subscribe(aliceSession, "/topic/games/" + gameId, GameResponse.class);
        BlockingQueue<GameResponse> bobUpdates = subscribe(bobSession, "/topic/games/" + gameId, GameResponse.class);

        String[][] moves = {{"alice", "f2f3"}, {"bob", "e7e5"}, {"alice", "g2g4"}, {"bob", "d8h4"}};
        GameResponse lastSeenByBob = null;
        for (String[] move : moves) {
            StompSession session = move[0].equals("alice") ? aliceSession : bobSession;
            session.send("/app/games/" + gameId + "/moves", Map.of("uci", move[1]));
            GameResponse seenByAlice = aliceUpdates.poll(5, SECONDS);
            lastSeenByBob = bobUpdates.poll(5, SECONDS);
            assertThat(seenByAlice).isNotNull();
            assertThat(lastSeenByBob).isEqualTo(seenByAlice);
            assertThat(seenByAlice.moves().getLast().uci()).isEqualTo(move[1]);
        }

        assertThat(lastSeenByBob.state()).isEqualTo(GameState.FINISHED);
        assertThat(lastSeenByBob.result()).isEqualTo(GameResult.BLACK_WINS);
        assertThat(lastSeenByBob.termination()).isEqualTo(Termination.CHECKMATE);
    }

    @Test
    void reconnectingPlayerReceivesTheCurrentState() throws Exception {
        StompSession aliceSession = connect(alice);
        BlockingQueue<GameResponse> aliceUpdates = subscribe(aliceSession, "/topic/games/" + gameId, GameResponse.class);
        aliceSession.send("/app/games/" + gameId + "/moves", Map.of("uci", "e2e4"));
        assertThat(aliceUpdates.poll(5, SECONDS)).isNotNull();
        aliceSession.disconnect();

        StompSession reconnected = connect(alice);
        GameResponse state = subscribe(reconnected, "/app/games/" + gameId, GameResponse.class).poll(5, SECONDS);

        assertThat(state).isNotNull();
        assertThat(state.moves()).extracting(GameResponse.MoveResponse::san).containsExactly("e4");
        assertThat(state.sideToMove()).isEqualTo(Color.BLACK);
    }

    @Test
    void errorsAreSentOnlyToThePlayerConcerned() throws Exception {
        StompSession aliceSession = connect(alice);
        StompSession bobSession = connect(bob);
        BlockingQueue<Map> aliceErrors = subscribe(aliceSession, "/user/queue/errors", Map.class);
        BlockingQueue<Map> bobErrors = subscribe(bobSession, "/user/queue/errors", Map.class);
        BlockingQueue<GameResponse> updates = subscribe(aliceSession, "/topic/games/" + gameId, GameResponse.class);

        bobSession.send("/app/games/" + gameId + "/moves", Map.of("uci", "e7e5"));
        aliceSession.send("/app/games/" + gameId + "/moves", Map.of("uci", "e2e5"));

        assertThat(bobErrors.poll(5, SECONDS)).containsEntry("status", 409);
        assertThat(aliceErrors.poll(5, SECONDS)).containsEntry("status", 422);
        assertThat(updates.poll(1, SECONDS)).isNull();
    }

    @Test
    void connectionWithoutValidTokenIsNeverEstablished() {
        StompHeaders forged = new StompHeaders();
        forged.add("Authorization", "Bearer forged.token.value");

        for (StompHeaders headers : new StompHeaders[] {new StompHeaders(), forged}) {
            var connection = stompClient.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
                    new StompSessionHandlerAdapter() {
                    });
            assertThatExceptionOfType(TimeoutException.class).isThrownBy(() -> connection.get(2, SECONDS));
        }
    }

    @Test
    void clientsCannotPublishDirectlyOnAGameTopic() throws Exception {
        StompSession aliceSession = connect(alice);
        StompSession bobSession = connect(bob);
        BlockingQueue<Map> bobUpdates = subscribe(bobSession, "/topic/games/" + gameId, Map.class);

        aliceSession.send("/topic/games/" + gameId, Map.of("state", "FINISHED"));

        assertThat(bobUpdates.poll(1, SECONDS)).isNull();
    }

    private StompSession connect(Player player) throws Exception {
        StompHeaders headers = new StompHeaders();
        headers.add("Authorization", "Bearer " + tokenService.issue(player).accessToken());
        return connect(headers);
    }

    private StompSession connect(StompHeaders headers) throws Exception {
        return stompClient.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() {
                }).get(5, SECONDS);
    }

    /**
     * S'abonne, puis fait un aller-retour par le serveur : les trames d'une session étant traitées
     * dans l'ordre, la réponse prouve que l'abonnement est actif avant le premier envoi.
     */
    private <T> BlockingQueue<T> subscribe(StompSession session, String destination, Class<T> type) throws Exception {
        BlockingQueue<T> received = subscribeWithoutWaiting(session, destination, type);
        if (!destination.startsWith("/app/")) {
            assertThat(subscribeWithoutWaiting(session, "/app/games/" + gameId, Map.class).poll(5, SECONDS)).isNotNull();
        }
        return received;
    }

    private static <T> BlockingQueue<T> subscribeWithoutWaiting(StompSession session, String destination, Class<T> type) {
        BlockingQueue<T> received = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return type;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((T) payload);
            }
        });
        return received;
    }
}
