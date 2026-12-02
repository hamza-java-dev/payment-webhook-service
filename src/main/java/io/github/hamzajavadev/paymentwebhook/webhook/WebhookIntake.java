package io.github.hamzajavadev.paymentwebhook.webhook;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class WebhookIntake {

    private static final Logger log = LoggerFactory.getLogger(WebhookIntake.class);

    private final WebhookSignatureVerifier verifier;
    private final WebhookEventParser parser;
    private final WebhookProcessor processor;

    public WebhookIntake(WebhookSignatureVerifier verifier, WebhookEventParser parser, WebhookProcessor processor) {
        this.verifier = verifier;
        this.parser = parser;
        this.processor = processor;
    }

    public WebhookResponse receive(String provider, String timestamp, String signature, String body) {
        verifier.verify(provider, timestamp, signature, body);
        WebhookEvent event = parser.parse(body);
        WebhookOutcome outcome = processor.process(provider, event, body);
        log.info("webhook received provider={} eventId={} payment={} outcome={}",
                provider, event.eventId(), event.paymentReference(), outcome);
        return new WebhookResponse(event.eventId(), outcome);
    }
}
