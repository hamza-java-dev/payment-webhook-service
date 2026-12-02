package io.github.hamzajavadev.paymentwebhook.webhook;

import io.github.hamzajavadev.paymentwebhook.error.NotFoundException;
import io.github.hamzajavadev.paymentwebhook.error.UnauthorizedException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookSignatureVerifierTest {

    private static final String SECRET = "test-secret";
    private static final String BODY = "{\"eventId\":\"evt_1\"}";
    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    private final WebhookSignatureVerifier verifier = new WebhookSignatureVerifier(
            new WebhookProperties(Duration.ofMinutes(5), Map.of("acme-pay", new WebhookProperties.Provider(SECRET))),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void acceptsAFreshCorrectlySignedRequest() {
        long timestamp = NOW.getEpochSecond();

        assertThatCode(() -> verifier.verify("acme-pay", String.valueOf(timestamp), sign(timestamp, BODY), BODY))
                .doesNotThrowAnyException();
    }

    @Test
    void acceptsAnUppercaseHexSignature() {
        long timestamp = NOW.getEpochSecond();

        assertThatCode(() -> verifier.verify("acme-pay", String.valueOf(timestamp),
                sign(timestamp, BODY).toUpperCase(Locale.ROOT), BODY))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsABodyChangedAfterSigning() {
        long timestamp = NOW.getEpochSecond();

        assertThatThrownBy(() -> verifier.verify("acme-pay", String.valueOf(timestamp), sign(timestamp, BODY), BODY + " "))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsASignatureMadeWithAnotherSecret() {
        long timestamp = NOW.getEpochSecond();
        String forged = WebhookSignatures.sign("other-secret", timestamp, BODY);

        assertThatThrownBy(() -> verifier.verify("acme-pay", String.valueOf(timestamp), forged, BODY))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsAReplayedRequestOutsideTheTimestampWindow() {
        long sixMinutesAgo = NOW.minus(Duration.ofMinutes(6)).getEpochSecond();

        assertThatThrownBy(() -> verifier.verify("acme-pay", String.valueOf(sixMinutesAgo), sign(sixMinutesAgo, BODY), BODY))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsMissingHeaders() {
        assertThatThrownBy(() -> verifier.verify("acme-pay", null, null, BODY))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsAnUnknownProvider() {
        long timestamp = NOW.getEpochSecond();

        assertThatThrownBy(() -> verifier.verify("unknown", String.valueOf(timestamp), sign(timestamp, BODY), BODY))
                .isInstanceOf(NotFoundException.class);
    }

    private static String sign(long timestamp, String body) {
        return WebhookSignatures.sign(SECRET, timestamp, body);
    }
}
