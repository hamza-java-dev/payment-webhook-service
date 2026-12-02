package io.github.hamzajavadev.paymentwebhook.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository repository;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transactions;
    private final OutboxProperties properties;
    private final Clock clock;

    public OutboxRelay(OutboxRepository repository, KafkaTemplate<String, String> kafka,
                       TransactionTemplate transactions, OutboxProperties properties, Clock clock) {
        this.repository = repository;
        this.kafka = kafka;
        this.transactions = transactions;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${outbox.poll-interval:PT1S}")
    public void publishPending() {
        transactions.executeWithoutResult(status -> {
            List<OutboxEvent> batch = repository.lockPublishable(clock.instant(), properties.maxAttempts(), properties.batchSize());
            batch.forEach(this::publish);
        });
    }

    private void publish(OutboxEvent event) {
        try {
            send(event);
            event.markPublished(clock.instant());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            fail(event, e);
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            fail(event, e);
        }
    }

    private void send(OutboxEvent event) throws InterruptedException, ExecutionException, TimeoutException {
        ProducerRecord<String, String> record = new ProducerRecord<>(properties.topic(), event.getAggregateId(), event.getPayload());
        record.headers().add("event-id", event.getId().toString().getBytes(StandardCharsets.UTF_8));
        record.headers().add("event-type", event.getEventType().getBytes(StandardCharsets.UTF_8));
        kafka.send(record).get(properties.sendTimeout().toMillis(), TimeUnit.MILLISECONDS);
    }

    private void fail(OutboxEvent event, Exception cause) {
        int attempt = event.getAttempts() + 1;
        event.markFailed(cause.toString(), clock.instant().plus(properties.backoffAfter(attempt)));
        if (attempt >= properties.maxAttempts()) {
            log.error("outbox gave up eventId={} aggregate={} attempts={}", event.getId(), event.getAggregateId(), attempt, cause);
        } else {
            log.warn("outbox publish failed eventId={} aggregate={} attempt={} error={}",
                    event.getId(), event.getAggregateId(), attempt, cause.toString());
        }
    }
}
