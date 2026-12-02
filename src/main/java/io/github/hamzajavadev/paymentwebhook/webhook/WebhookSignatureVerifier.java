package io.github.hamzajavadev.paymentwebhook.webhook;

import io.github.hamzajavadev.paymentwebhook.error.NotFoundException;
import io.github.hamzajavadev.paymentwebhook.error.UnauthorizedException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

@Component
public class WebhookSignatureVerifier {

    private final WebhookProperties properties;
    private final Clock clock;

    public WebhookSignatureVerifier(WebhookProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void verify(String provider, String timestamp, String signature, String body) {
        String secret = properties.secretFor(provider)
                .orElseThrow(() -> new NotFoundException("Unknown webhook provider " + provider));
        long sentAt = parseTimestamp(timestamp)
                .filter(this::withinTolerance)
                .orElseThrow(() -> new UnauthorizedException("Webhook timestamp is missing or outside the allowed window"));
        String expected = WebhookSignatures.sign(secret, sentAt, body);
        if (!matches(expected, signature)) {
            throw new UnauthorizedException("Webhook signature does not match");
        }
    }

    private Optional<Long> parseTimestamp(String timestamp) {
        try {
            return Optional.ofNullable(timestamp).map(Long::parseLong);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private boolean withinTolerance(long epochSeconds) {
        Duration skew = Duration.between(Instant.ofEpochSecond(epochSeconds), clock.instant()).abs();
        return skew.compareTo(properties.signatureTolerance()) <= 0;
    }

    private static boolean matches(String expected, String provided) {
        return provided != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.US_ASCII),
                provided.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
    }
}
