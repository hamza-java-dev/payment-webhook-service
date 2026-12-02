package io.github.hamzajavadev.paymentwebhook.webhook;

import io.github.hamzajavadev.paymentwebhook.payment.PaymentStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record WebhookEvent(
        @NotBlank @Size(max = 128) String eventId,
        @NotBlank @Size(max = 64) String paymentReference,
        @NotNull PaymentStatus status,
        @NotNull Instant occurredAt) {
}
