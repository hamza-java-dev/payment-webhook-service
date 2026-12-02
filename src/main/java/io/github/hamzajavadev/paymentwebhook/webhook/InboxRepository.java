package io.github.hamzajavadev.paymentwebhook.webhook;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.UUID;

public interface InboxRepository extends JpaRepository<InboxEntry, UUID> {

    boolean existsByProviderAndEventId(String provider, String eventId);

    @Modifying
    @Query(value = """
            insert into webhook_inbox (id, provider, event_id, payload, outcome, received_at)
            values (:id, :provider, :eventId, :payload, :outcome, :receivedAt)
            on conflict (provider, event_id) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(UUID id, String provider, String eventId, String payload, String outcome, Instant receivedAt);
}
