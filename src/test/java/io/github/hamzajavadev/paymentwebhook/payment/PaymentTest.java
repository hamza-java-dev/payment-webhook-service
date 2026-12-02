package io.github.hamzajavadev.paymentwebhook.payment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentTest {

    private static final Instant T0 = Instant.parse("2026-01-15T10:00:00Z");

    @ParameterizedTest(name = "{0} -> {1} allowed={2}")
    @CsvSource({
            "PENDING,   COMPLETED, true",
            "PENDING,   FAILED,    true",
            "PENDING,   REFUNDED,  false",
            "COMPLETED, REFUNDED,  true",
            "COMPLETED, FAILED,    false",
            "FAILED,    COMPLETED, false",
            "REFUNDED,  COMPLETED, false"
    })
    void followsTheAllowedTransitions(PaymentStatus from, PaymentStatus to, boolean allowed) {
        assertThat(from.canMoveTo(to)).isEqualTo(allowed);
    }

    @Test
    void appliesAnAllowedTransitionAndRemembersWhenItHappened() {
        Payment payment = newPayment();

        StatusChange change = payment.apply(PaymentStatus.COMPLETED, T0.plusSeconds(5), T0.plusSeconds(6));

        assertThat(change).isEqualTo(new StatusChange.Applied(PaymentStatus.PENDING, PaymentStatus.COMPLETED));
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(payment.getLastEventAt()).isEqualTo(T0.plusSeconds(5));
    }

    @Test
    void ignoresAnEventOlderThanTheLastAppliedOne() {
        Payment payment = newPayment();
        payment.apply(PaymentStatus.COMPLETED, T0.plusSeconds(10), T0.plusSeconds(11));

        StatusChange change = payment.apply(PaymentStatus.REFUNDED, T0.plusSeconds(5), T0.plusSeconds(12));

        assertThat(change).isInstanceOf(StatusChange.Ignored.class);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
    }

    @Test
    void ignoresARepeatedStatus() {
        Payment payment = newPayment();
        payment.apply(PaymentStatus.FAILED, T0.plusSeconds(1), T0.plusSeconds(1));

        StatusChange change = payment.apply(PaymentStatus.FAILED, T0.plusSeconds(2), T0.plusSeconds(2));

        assertThat(change).isInstanceOf(StatusChange.Ignored.class);
    }

    @Test
    void ignoresATransitionTheStateMachineForbids() {
        Payment payment = newPayment();

        StatusChange change = payment.apply(PaymentStatus.REFUNDED, T0.plusSeconds(1), T0.plusSeconds(1));

        assertThat(change).isInstanceOf(StatusChange.Ignored.class);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    private static Payment newPayment() {
        return Payment.pending("PAY-1", new BigDecimal("100.00"), "EUR", T0);
    }
}
