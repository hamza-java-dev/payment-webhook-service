package io.github.hamzajavadev.paymentwebhook.webhook;

public record WebhookResponse(String eventId, WebhookOutcome outcome) {
}
