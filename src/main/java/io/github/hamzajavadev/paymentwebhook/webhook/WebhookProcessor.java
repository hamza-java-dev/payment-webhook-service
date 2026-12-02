package io.github.hamzajavadev.paymentwebhook.webhook;

import io.github.hamzajavadev.paymentwebhook.outbox.OutboxWriter;
import io.github.hamzajavadev.paymentwebhook.payment.Payment;
import io.github.hamzajavadev.paymentwebhook.payment.PaymentRepository;
import io.github.hamzajavadev.paymentwebhook.payment.PaymentStatusChanged;
import io.github.hamzajavadev.paymentwebhook.payment.StatusChange;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

@Service
public class WebhookProcessor {

    private static final Logger log = LoggerFactory.getLogger(WebhookProcessor.class);

    private final InboxRepository inbox;
    private final PaymentRepository payments;
    private final OutboxWriter outbox;
    private final Clock clock;

    public WebhookProcessor(InboxRepository inbox, PaymentRepository payments, OutboxWriter outbox, Clock clock) {
        this.inbox = inbox;
        this.payments = payments;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional
    public WebhookOutcome process(String provider, WebhookEvent event, String payload) {
        Optional<Payment> payment = payments.findForUpdate(event.paymentReference());
        return inbox.existsByProviderAndEventId(provider, event.eventId())
                ? WebhookOutcome.DUPLICATE
                : record(provider, event, payload, payment.map(p -> applyTo(p, event)).orElse(WebhookOutcome.UNMATCHED));
    }

    private WebhookOutcome record(String provider, WebhookEvent event, String payload, WebhookOutcome outcome) {
        int inserted = inbox.insertIfAbsent(UUID.randomUUID(), provider, event.eventId(), payload, outcome.name(), clock.instant());
        if (inserted == 0) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        }
        return inserted == 0 ? WebhookOutcome.DUPLICATE : outcome;
    }

    private WebhookOutcome applyTo(Payment payment, WebhookEvent event) {
        return switch (payment.apply(event.status(), event.occurredAt(), clock.instant())) {
            case StatusChange.Applied applied -> {
                outbox.append(payment.getReference(), PaymentStatusChanged.of(payment, applied, event.occurredAt()));
                yield WebhookOutcome.APPLIED;
            }
            case StatusChange.Ignored ignored -> {
                log.info("webhook ignored eventId={} payment={} reason={}",
                        event.eventId(), payment.getReference(), ignored.reason());
                yield WebhookOutcome.IGNORED;
            }
        };
    }
}
