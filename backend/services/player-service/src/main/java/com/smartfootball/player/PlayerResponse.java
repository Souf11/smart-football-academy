package com.smartfootball.player;

import java.time.LocalDate;
import java.util.UUID;

public record PlayerResponse(UUID id, UUID teamId, String firstName, String lastName,
        LocalDate dateOfBirth, Position position, DominantFoot dominantFoot, boolean archived) {}
