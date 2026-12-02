package io.github.hamzajavadev.paymentwebhook;

import io.github.hamzajavadev.paymentwebhook.outbox.OutboxRepository;
import io.github.hamzajavadev.paymentwebhook.payment.PaymentStatus;
import io.github.hamzajavadev.paymentwebhook.payment.PaymentView;
import io.github.hamzajavadev.paymentwebhook.webhook.WebhookController;
import io.github.hamzajavadev.paymentwebhook.webhook.WebhookOutcome;
import io.github.hamzajavadev.paymentwebhook.webhook.WebhookResponse;
import io.github.hamzajavadev.paymentwebhook.webhook.WebhookSignatures;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.kafka.KafkaConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "webhooks.providers.acme-pay.secret=" + WebhookFlowIT.SECRET,
        "outbox.poll-interval=PT0.2S"
})
@Import(TestcontainersConfiguration.class)
class WebhookFlowIT {

    static final String SECRET = "integration-test-secret";
    private static final String TOPIC = "payment-events";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private OutboxRepository outbox;

    @Autowired
    private KafkaConnectionDetails kafka;

    @Test
    void appliesAStatusChangeOnceWhenTheProviderDeliversItTwice() {
        String reference = createPayment();
        String event = event("evt-" + UUID.randomUUID(), reference, PaymentStatus.COMPLETED, Instant.now());

        assertThat(deliver(event).getBody().outcome()).isEqualTo(WebhookOutcome.APPLIED);
        assertThat(deliver(event).getBody().outcome()).isEqualTo(WebhookOutcome.DUPLICATE);

        assertThat(payment(reference).status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(outbox.findByAggregateId(reference)).hasSize(1);
        List<ConsumerRecord<String, String>> published = awaitPublished(reference, 1);
        assertThat(published.getFirst().value()).contains("\"newStatus\":\"COMPLETED\"");
    }

    @Test
    void processesConcurrentDuplicateDeliveriesExactlyOnce() throws Exception {
        String reference = createPayment();
        String event = event("evt-" + UUID.randomUUID(), reference, PaymentStatus.COMPLETED, Instant.now());
        Callable<WebhookOutcome> delivery = () -> deliver(event).getBody().outcome();

        List<WebhookOutcome> outcomes = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(5)) {
            List<Future<WebhookOutcome>> futures = pool.invokeAll(IntStream.range(0, 5).mapToObj(i -> delivery).toList());
            for (Future<WebhookOutcome> future : futures) {
                outcomes.add(future.get());
            }
        }

        assertThat(outcomes).containsOnlyOnce(WebhookOutcome.APPLIED)
                .filteredOn(outcome -> outcome != WebhookOutcome.APPLIED)
                .containsOnly(WebhookOutcome.DUPLICATE);
        assertThat(outbox.findByAggregateId(reference)).hasSize(1);
    }

    @Test
    void ignoresAnEventThatArrivesOutOfOrder() {
        String reference = createPayment();
        Instant completedAt = Instant.now();

        deliver(event("evt-" + UUID.randomUUID(), reference, PaymentStatus.COMPLETED, completedAt));
        ResponseEntity<WebhookResponse> late =
                deliver(event("evt-" + UUID.randomUUID(), reference, PaymentStatus.FAILED, completedAt.minusSeconds(30)));

        assertThat(late.getBody().outcome()).isEqualTo(WebhookOutcome.IGNORED);
        assertThat(payment(reference).status()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(outbox.findByAggregateId(reference)).hasSize(1);
    }

    @Test
    void acknowledgesAnEventForAnUnknownPaymentWithoutChangingAnything() {
        String reference = "PAY-" + UUID.randomUUID();

        ResponseEntity<WebhookResponse> response =
                deliver(event("evt-" + UUID.randomUUID(), reference, PaymentStatus.COMPLETED, Instant.now()));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().outcome()).isEqualTo(WebhookOutcome.UNMATCHED);
        assertThat(outbox.findByAggregateId(reference)).isEmpty();
    }

    @Test
    void rejectsARequestWithAForgedSignature() {
        String reference = createPayment();
        String event = event("evt-" + UUID.randomUUID(), reference, PaymentStatus.COMPLETED, Instant.now());
        HttpHeaders headers = signedHeaders(event);
        headers.set(WebhookController.SIGNATURE_HEADER, WebhookSignatures.sign("wrong-secret", Instant.now().getEpochSecond(), event));

        ResponseEntity<String> response = rest.postForEntity("/webhooks/acme-pay", new HttpEntity<>(event, headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(payment(reference).status()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void rejectsAMalformedPayload() {
        String event = "{\"eventId\":\"evt-1\",\"status\":\"SETTLED\"}";

        ResponseEntity<String> response = rest.postForEntity("/webhooks/acme-pay", new HttpEntity<>(event, signedHeaders(event)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private String createPayment() {
        String reference = "PAY-" + UUID.randomUUID();
        Map<String, Object> request = Map.of("reference", reference, "amount", "125.50", "currency", "EUR");
        ResponseEntity<PaymentView> response = rest.postForEntity("/payments", request, PaymentView.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return reference;
    }

    private PaymentView payment(String reference) {
        return rest.getForObject("/payments/{reference}", PaymentView.class, reference);
    }

    private ResponseEntity<WebhookResponse> deliver(String event) {
        return rest.postForEntity("/webhooks/acme-pay", new HttpEntity<>(event, signedHeaders(event)), WebhookResponse.class);
    }

    private static HttpHeaders signedHeaders(String body) {
        long timestamp = Instant.now().getEpochSecond();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(WebhookController.TIMESTAMP_HEADER, String.valueOf(timestamp));
        headers.set(WebhookController.SIGNATURE_HEADER, WebhookSignatures.sign(SECRET, timestamp, body));
        return headers;
    }

    private static String event(String eventId, String reference, PaymentStatus status, Instant occurredAt) {
        return """
                {"eventId":"%s","paymentReference":"%s","status":"%s","occurredAt":"%s"}"""
                .formatted(eventId, reference, status, occurredAt);
    }

    private List<ConsumerRecord<String, String>> awaitPublished(String reference, int expected) {
        List<ConsumerRecord<String, String>> received = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, String.join(",", kafka.getBootstrapServers()),
                ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"),
                new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(TOPIC));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> {
                    if (reference.equals(record.key())) {
                        received.add(record);
                    }
                });
                return received.size() >= expected;
            });
        }
        return received;
    }
}
