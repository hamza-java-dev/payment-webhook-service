package io.github.hamzajavadev.paymentwebhook.payment;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentView(String reference, BigDecimal amount, String currency, PaymentStatus status, Instant lastEventAt) {

    static PaymentView of(Payment payment) {
        return new PaymentView(payment.getReference(), payment.getAmount(), payment.getCurrency(),
                payment.getStatus(), payment.getLastEventAt());
    }
}
