package com.smartfootball.academy;

import java.util.UUID;

public record TeamResponse(UUID id, UUID academyId, String name, TeamCategory category, String season, boolean archived) {}
