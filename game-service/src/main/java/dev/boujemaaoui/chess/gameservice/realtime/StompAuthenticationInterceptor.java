package dev.boujemaaoui.chess.gameservice.realtime;

import java.util.regex.Pattern;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.stereotype.Component;

/**
 * Authentifie la connexion STOMP avec le même jeton JWT que l'API REST, envoyé dans l'en-tête
 * {@code Authorization} de la trame CONNECT. Limite aussi les destinations : un client ne publie
 * que sur {@code /app/...}, jamais directement sur une partie qu'il pourrait falsifier.
 */
@Component
public class StompAuthenticationInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Pattern ALLOWED_SUBSCRIPTIONS =
            Pattern.compile("/topic/games/\\d+|/app/games/\\d+|/user/queue/errors");

    private final JwtDecoder jwtDecoder;
    private final JwtAuthenticationConverter authenticationConverter;

    public StompAuthenticationInterceptor(JwtDecoder jwtDecoder, JwtAuthenticationConverter authenticationConverter) {
        this.jwtDecoder = jwtDecoder;
        this.authenticationConverter = authenticationConverter;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        StompCommand command = accessor.getCommand();
        if (command == StompCommand.CONNECT) {
            accessor.setUser(authenticate(accessor.getFirstNativeHeader("Authorization")));
        } else if (command == StompCommand.SEND) {
            requireUser(accessor);
            requireDestination(accessor, accessor.getDestination() != null && accessor.getDestination().startsWith("/app/"));
        } else if (command == StompCommand.SUBSCRIBE) {
            requireUser(accessor);
            requireDestination(accessor, accessor.getDestination() != null
                    && ALLOWED_SUBSCRIPTIONS.matcher(accessor.getDestination()).matches());
        }
        return message;
    }

    private Authentication authenticate(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            throw new MessagingException("Authentification requise : en-tête Authorization: Bearer <jeton> absent.");
        }
        try {
            return authenticationConverter.convert(jwtDecoder.decode(authorization.substring(BEARER_PREFIX.length())));
        } catch (JwtException e) {
            throw new MessagingException("Authentification requise : jeton invalide ou expiré.");
        }
    }

    private static void requireUser(StompHeaderAccessor accessor) {
        if (accessor.getUser() == null) {
            throw new MessagingException("Authentification requise.");
        }
    }

    private static void requireDestination(StompHeaderAccessor accessor, boolean allowed) {
        if (!allowed) {
            throw new MessagingException("Destination non autorisée : " + accessor.getDestination());
        }
    }
}
