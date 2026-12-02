package io.github.hamzajavadev.paymentwebhook.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    @Query(value = """
            select * from outbox_event
            where published_at is null
              and next_attempt_at <= :now
              and attempts < :maxAttempts
            order by created_at
            limit :limit
            for update skip locked
            """, nativeQuery = true)
    List<OutboxEvent> lockPublishable(Instant now, int maxAttempts, int limit);

    List<OutboxEvent> findByAggregateId(String aggregateId);
}
