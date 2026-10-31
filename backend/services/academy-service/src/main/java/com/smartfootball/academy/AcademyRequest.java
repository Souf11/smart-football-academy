package com.smartfootball.academy;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AcademyRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 100) String city) {}
