package com.smartfootball.analytics;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CreateMetricRequest(
        @NotNull UUID teamId,
        @NotBlank @Size(max = 100) String metric,
        @NotNull @Digits(integer = 12, fraction = 6) BigDecimal value,
        @NotNull Instant recordedAt) { }
