package dev.boujemaaoui.chess.gameservice.game;

import dev.boujemaaoui.chess.gameservice.common.PageResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "bearer")
public class GameController {

    private final GameService gameService;

    public GameController(GameService gameService) {
        this.gameService = gameService;
    }

    @PostMapping("/api/games")
    @ResponseStatus(HttpStatus.CREATED)
    public GameResponse createChallenge(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateChallengeRequest request) {
        return gameService.createChallenge(playerId(jwt), request.color(), request.timeControl());
    }

    @GetMapping("/api/games/open")
    public PageResponse<GameSummary> openChallenges(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return gameService.openChallenges(page, size);
    }

    @PostMapping("/api/games/{gameId}/join")
    public GameResponse join(@AuthenticationPrincipal Jwt jwt, @PathVariable long gameId) {
        return gameService.join(gameId, playerId(jwt));
    }

    @GetMapping("/api/games/{gameId}")
    public GameResponse getGame(@PathVariable long gameId) {
        return gameService.getGame(gameId);
    }

    @PostMapping("/api/games/{gameId}/moves")
    public GameResponse playMove(
            @AuthenticationPrincipal Jwt jwt, @PathVariable long gameId, @Valid @RequestBody PlayMoveRequest request) {
        return gameService.playMove(gameId, playerId(jwt), request.uci());
    }

    @PostMapping("/api/games/{gameId}/resign")
    public GameResponse resign(@AuthenticationPrincipal Jwt jwt, @PathVariable long gameId) {
        return gameService.resign(gameId, playerId(jwt));
    }

    @PostMapping("/api/games/{gameId}/draw/offer")
    public GameResponse offerDraw(@AuthenticationPrincipal Jwt jwt, @PathVariable long gameId) {
        return gameService.offerDraw(gameId, playerId(jwt));
    }

    @PostMapping("/api/games/{gameId}/draw/accept")
    public GameResponse acceptDraw(@AuthenticationPrincipal Jwt jwt, @PathVariable long gameId) {
        return gameService.acceptDraw(gameId, playerId(jwt));
    }

    @PostMapping("/api/games/{gameId}/draw/decline")
    public GameResponse declineDraw(@AuthenticationPrincipal Jwt jwt, @PathVariable long gameId) {
        return gameService.declineDraw(gameId, playerId(jwt));
    }

    @GetMapping("/api/players/{playerId}/games")
    public PageResponse<GameSummary> history(
            @PathVariable long playerId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return gameService.history(playerId, page, size);
    }

    private static long playerId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }
}
