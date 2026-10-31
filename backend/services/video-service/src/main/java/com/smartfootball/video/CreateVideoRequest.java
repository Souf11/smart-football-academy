package com.smartfootball.video;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateVideoRequest(
        @NotNull UUID teamId,
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 1024) String objectKey) { }
