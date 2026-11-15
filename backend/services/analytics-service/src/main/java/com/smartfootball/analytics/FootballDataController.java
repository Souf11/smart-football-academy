package com.smartfootball.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/api/v1/analytics/football")
public class FootballDataController {
    private final FootballDataClient client;
    public FootballDataController(FootballDataClient client) { this.client = client; }
    @GetMapping("/fixtures")
    @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','ANALYST')")
    public JsonNode fixtures(@RequestParam @Min(1) @Max(10000) int league,
                             @RequestParam @Min(1900) @Max(2100) int season) {
        return client.fixtures(league, season);
    }
}
