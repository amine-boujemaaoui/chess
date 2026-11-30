package dev.boujemaaoui.chess.gameservice.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

class StompAuthenticationInterceptorTest {

    private final JwtDecoder jwtDecoder = mock(JwtDecoder.class);
    private final StompAuthenticationInterceptor interceptor =
            new StompAuthenticationInterceptor(jwtDecoder, new JwtAuthenticationConverter());
    private final MessageChannel channel = mock(MessageChannel.class);

    @Test
    void connectWithValidTokenAuthenticatesThePlayer() {
        Jwt jwt = Jwt.withTokenValue("valid").header("alg", "HS256").subject("42").issuedAt(Instant.now()).build();
        when(jwtDecoder.decode("valid")).thenReturn(jwt);
        StompHeaderAccessor connect = accessor(StompCommand.CONNECT, null);
        connect.addNativeHeader("Authorization", "Bearer valid");

        Message<?> result = interceptor.preSend(message(connect), channel);

        assertThat(StompHeaderAccessor.wrap(result).getUser().getName()).isEqualTo("42");
    }

    @Test
    void connectWithoutTokenIsRefused() {
        assertThatExceptionOfType(MessagingException.class)
                .isThrownBy(() -> interceptor.preSend(message(accessor(StompCommand.CONNECT, null)), channel));
    }

    @Test
    void connectWithInvalidTokenIsRefused() {
        when(jwtDecoder.decode("forged")).thenThrow(new BadJwtException("bad signature"));
        StompHeaderAccessor connect = accessor(StompCommand.CONNECT, null);
        connect.addNativeHeader("Authorization", "Bearer forged");

        assertThatExceptionOfType(MessagingException.class).isThrownBy(() -> interceptor.preSend(message(connect), channel));
    }

    @Test
    void unauthenticatedSendIsRefused() {
        assertThatExceptionOfType(MessagingException.class)
                .isThrownBy(() -> interceptor.preSend(message(accessor(StompCommand.SEND, "/app/games/1/moves")), channel));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/games/1", "/queue/anything", "/user/42/queue/errors"})
    void sendOutsideApplicationDestinationsIsRefused(String destination) {
        StompHeaderAccessor send = accessor(StompCommand.SEND, destination);
        send.setUser(new UsernamePasswordAuthenticationToken("42", null));

        assertThatExceptionOfType(MessagingException.class).isThrownBy(() -> interceptor.preSend(message(send), channel));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/games/1", "/app/games/1", "/user/queue/errors"})
    void subscriptionToGamesAndOwnErrorsIsAllowed(String destination) {
        StompHeaderAccessor subscribe = accessor(StompCommand.SUBSCRIBE, destination);
        subscribe.setUser(new UsernamePasswordAuthenticationToken("42", null));

        assertThat(interceptor.preSend(message(subscribe), channel)).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/topic/anything", "/user/7/queue/errors", "/queue/errors"})
    void subscriptionElsewhereIsRefused(String destination) {
        StompHeaderAccessor subscribe = accessor(StompCommand.SUBSCRIBE, destination);
        subscribe.setUser(new UsernamePasswordAuthenticationToken("42", null));

        assertThatExceptionOfType(MessagingException.class).isThrownBy(() -> interceptor.preSend(message(subscribe), channel));
    }

    private static StompHeaderAccessor accessor(StompCommand command, String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setDestination(destination);
        accessor.setLeaveMutable(true);
        return accessor;
    }

    private static Message<byte[]> message(StompHeaderAccessor accessor) {
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
