package io.github.hamzajavadev.paymentwebhook.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment")
public class Payment {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "reference", nullable = false, length = 64)
    private String reference;

    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private PaymentStatus status;

    @Column(name = "last_event_at")
    private Instant lastEventAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Payment() {
    }

    private Payment(String reference, BigDecimal amount, String currency, Instant now) {
        this.id = UUID.randomUUID();
        this.reference = reference;
        this.amount = amount;
        this.currency = currency;
        this.status = PaymentStatus.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Payment pending(String reference, BigDecimal amount, String currency, Instant now) {
        return new Payment(reference, amount, currency, now);
    }

    public StatusChange apply(PaymentStatus target, Instant occurredAt, Instant now) {
        StatusChange change = decide(target, occurredAt);
        if (change instanceof StatusChange.Applied) {
            this.status = target;
            this.lastEventAt = occurredAt;
            this.updatedAt = now;
        }
        return change;
    }

    private StatusChange decide(PaymentStatus target, Instant occurredAt) {
        boolean stale = lastEventAt != null && occurredAt.isBefore(lastEventAt);
        return stale ? new StatusChange.Ignored("event occurred before the last applied event")
                : status == target ? new StatusChange.Ignored("payment is already " + target)
                : status.canMoveTo(target) ? new StatusChange.Applied(status, target)
                : new StatusChange.Ignored("transition " + status + " -> " + target + " is not allowed");
    }

    public UUID getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public Instant getLastEventAt() {
        return lastEventAt;
    }
}
