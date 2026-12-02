package io.github.hamzajavadev.paymentwebhook.webhook;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.hamzajavadev.paymentwebhook.error.BadRequestException;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

@Component
public class WebhookEventParser {

    private final ObjectMapper objectMapper;
    private final Validator validator;

    public WebhookEventParser(ObjectMapper objectMapper, Validator validator) {
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    public WebhookEvent parse(String body) {
        WebhookEvent event = read(body);
        String violations = validator.validate(event).stream()
                .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                .sorted()
                .collect(Collectors.joining(", "));
        if (!violations.isEmpty()) {
            throw new BadRequestException("Invalid webhook payload: " + violations);
        }
        return event;
    }

    private WebhookEvent read(String body) {
        try {
            return objectMapper.readValue(body, WebhookEvent.class);
        } catch (JsonProcessingException e) {
            throw new BadRequestException("Webhook payload is not a valid event");
        }
    }
}
