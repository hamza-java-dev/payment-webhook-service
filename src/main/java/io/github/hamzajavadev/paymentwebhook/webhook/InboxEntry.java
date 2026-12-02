package io.github.hamzajavadev.paymentwebhook.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "webhook_inbox")
public class InboxEntry {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "provider", nullable = false, length = 32)
    private String provider;

    @Column(name = "event_id", nullable = false, length = 128)
    private String eventId;

    @Column(name = "payload", nullable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 16)
    private WebhookOutcome outcome;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    protected InboxEntry() {
    }

    public String getEventId() {
        return eventId;
    }

    public WebhookOutcome getOutcome() {
        return outcome;
    }
}
