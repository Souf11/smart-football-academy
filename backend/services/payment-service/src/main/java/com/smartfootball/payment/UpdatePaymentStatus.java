package com.smartfootball.payment;

import jakarta.validation.constraints.NotNull;

public record UpdatePaymentStatus(@NotNull PaymentStatus status) { }
