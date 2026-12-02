package io.github.hamzajavadev.paymentwebhook.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentStatusChanged(
        UUID eventId,
        String paymentReference,
        PaymentStatus previousStatus,
        PaymentStatus newStatus,
        BigDecimal amount,
        String currency,
        Instant occurredAt) {

    public static PaymentStatusChanged of(Payment payment, StatusChange.Applied change, Instant occurredAt) {
        return new PaymentStatusChanged(UUID.randomUUID(), payment.getReference(), change.from(), change.to(),
                payment.getAmount(), payment.getCurrency(), occurredAt);
    }
}
