package com.smartfootball.training;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record ScheduleRequest(
        @NotNull UUID teamId,
        @NotBlank @Size(max = 140) String title,
        @NotNull Instant startsAt,
        @Min(1) @Max(600) int durationMinutes,
        @NotBlank @Size(max = 160) String location,
        @Size(max = 140) String opponent) {
}
