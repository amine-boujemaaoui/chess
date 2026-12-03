package dev.boujemaaoui.chess.gameservice;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class GameServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(GameServiceApplication.class, args);
    }

    /** Horloge des pendules, remplaçable dans les tests. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
