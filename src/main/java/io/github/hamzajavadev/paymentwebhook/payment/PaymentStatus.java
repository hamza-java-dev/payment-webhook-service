package io.github.hamzajavadev.paymentwebhook.payment;

public enum PaymentStatus {
    PENDING,
    COMPLETED,
    FAILED,
    REFUNDED;

    public boolean canMoveTo(PaymentStatus target) {
        return switch (this) {
            case PENDING -> target == COMPLETED || target == FAILED;
            case COMPLETED -> target == REFUNDED;
            case FAILED, REFUNDED -> false;
        };
    }
}
