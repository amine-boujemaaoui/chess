package dev.boujemaaoui.chess.gameservice.game;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Diffuse l'état d'une partie sur {@code /topic/games/{id}}. Seulement après la validation de la
 * transaction : un coup refusé par le verrou optimiste n'est jamais annoncé.
 */
@Component
public class GameBroadcaster {

    private final SimpMessagingTemplate messagingTemplate;

    public GameBroadcaster(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @TransactionalEventListener
    public void broadcast(GameUpdatedEvent event) {
        messagingTemplate.convertAndSend(topic(event.game().id()), event.game());
    }

    public static String topic(long gameId) {
        return "/topic/games/" + gameId;
    }
}
