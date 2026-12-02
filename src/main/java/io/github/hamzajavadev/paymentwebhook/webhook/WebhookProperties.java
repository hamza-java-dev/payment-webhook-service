package io.github.hamzajavadev.paymentwebhook.webhook;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

@ConfigurationProperties("webhooks")
public record WebhookProperties(Duration signatureTolerance, Map<String, Provider> providers) {

    public WebhookProperties {
        signatureTolerance = signatureTolerance == null ? Duration.ofMinutes(5) : signatureTolerance;
        providers = providers == null ? Map.of() : Map.copyOf(providers);
    }

    public Optional<String> secretFor(String provider) {
        return Optional.ofNullable(providers.get(provider)).map(Provider::secret);
    }

    public record Provider(String secret) {
    }
}
