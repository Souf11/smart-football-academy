package com.smartfootball.academy;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;

public record AccessAssignmentsRequest(
        @NotNull @Size(max = 100) Set<@NotNull UUID> teamIds,
        @NotNull @Size(max = 100) Set<@NotNull UUID> playerIds) { }
