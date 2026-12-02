package io.github.hamzajavadev.paymentwebhook.webhook;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WebhookController {

    public static final String TIMESTAMP_HEADER = "Webhook-Timestamp";
    public static final String SIGNATURE_HEADER = "Webhook-Signature";

    private final WebhookIntake intake;

    public WebhookController(WebhookIntake intake) {
        this.intake = intake;
    }

    @PostMapping(path = "/webhooks/{provider}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public WebhookResponse receive(@PathVariable String provider,
                                   @RequestHeader(name = TIMESTAMP_HEADER, required = false) String timestamp,
                                   @RequestHeader(name = SIGNATURE_HEADER, required = false) String signature,
                                   @RequestBody String body) {
        return intake.receive(provider, timestamp, signature, body);
    }
}
