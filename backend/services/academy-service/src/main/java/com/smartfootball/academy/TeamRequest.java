package com.smartfootball.academy;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record TeamRequest(
        @NotNull UUID academyId,
        @NotBlank @Size(max = 100) String name,
        @NotNull TeamCategory category,
        @NotBlank @Pattern(regexp = "\\d{4}-\\d{4}", message = "must use YYYY-YYYY") String season) {}
