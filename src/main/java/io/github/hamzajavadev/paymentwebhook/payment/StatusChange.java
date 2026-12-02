package io.github.hamzajavadev.paymentwebhook.payment;

public sealed interface StatusChange {

    record Applied(PaymentStatus from, PaymentStatus to) implements StatusChange {
    }

    record Ignored(String reason) implements StatusChange {
    }
}
