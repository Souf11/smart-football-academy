package com.smartfootball.academy;

import java.util.UUID;

public record AcademyResponse(UUID id, String name, String city, boolean archived) {}
