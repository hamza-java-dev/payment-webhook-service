package io.github.hamzajavadev.paymentwebhook.outbox;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxPropertiesTest {

    private final OutboxProperties properties =
            new OutboxProperties("payment-events", 50, Duration.ofSeconds(5), 10, Duration.ofSeconds(2));

    @ParameterizedTest(name = "attempt {0} waits {1}s")
    @CsvSource({"1, 2", "2, 4", "3, 8", "5, 32", "9, 512", "10, 600", "40, 600"})
    void backsOffExponentiallyUpToTenMinutes(int attempt, long expectedSeconds) {
        assertThat(properties.backoffAfter(attempt)).isEqualTo(Duration.ofSeconds(expectedSeconds));
    }
}
