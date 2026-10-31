package com.smartfootball.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateNotificationRequest(
        @NotBlank @Size(max = 200) String recipientSubject,
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 2000) String message) { }
