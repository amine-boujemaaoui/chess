package dev.boujemaaoui.chess.gameservice.rating;

import dev.boujemaaoui.chess.gameservice.common.PageResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "bearer")
public class RankingController {

    private final RatingService ratingService;

    public RankingController(RatingService ratingService) {
        this.ratingService = ratingService;
    }

    @GetMapping("/api/players/ranking")
    public PageResponse<RankingEntry> ranking(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ratingService.ranking(page, size);
    }
}
