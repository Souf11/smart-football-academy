package com.smartfootball.medical;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record CreateMedicalRecord(@NotNull UUID playerId, @NotNull UUID teamId,
        @NotNull @PastOrPresent LocalDate recordedOn, @NotBlank @Size(max = 1000) String summary) { }
