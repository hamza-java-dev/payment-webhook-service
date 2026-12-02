package io.github.hamzajavadev.paymentwebhook.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("outbox")
public record OutboxProperties(String topic, int batchSize, Duration sendTimeout, int maxAttempts, Duration baseBackoff) {

    private static final Duration MAX_BACKOFF = Duration.ofMinutes(10);

    public Duration backoffAfter(int attempts) {
        Duration delay = baseBackoff.multipliedBy(1L << Math.min(Math.max(attempts - 1, 0), 16));
        return delay.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : delay;
    }
}
