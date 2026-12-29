package com.smartcart.order_service.service;

import com.smartcart.order_service.dto.response.ClaimedOutboxEvent;
import com.smartcart.order_service.entity.OutboxEvent;
import com.smartcart.order_service.repository.OutboxEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class OutboxClaimService {

    private final OutboxEventRepository outboxEventRepository;
    private final Duration claimDuration;

    public OutboxClaimService(
            OutboxEventRepository outboxEventRepository,
            @Value("${outbox.claim-duration:PT2M}") Duration claimDuration
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.claimDuration = claimDuration;
    }

    @Transactional
    public List<ClaimedOutboxEvent> claimEvents(int batchSize) {
        if (batchSize < 1) {
            throw new IllegalArgumentException(
                    "Batch size must be greater than zero"
            );
        }

        Instant now = Instant.now();
        Instant leaseExpiration = now.minus(claimDuration);

        List<OutboxEvent> events =
                outboxEventRepository.findEventsToClaim(
                        leaseExpiration,
                        batchSize
                );

        if (events.isEmpty()) {
            return List.of();
        }

        UUID claimToken = UUID.randomUUID();

        for (OutboxEvent event : events) {
            event.claim(claimToken, now);
        }

        outboxEventRepository.saveAllAndFlush(events);

        return events.stream()
                .map(event -> new ClaimedOutboxEvent(
                        event.getId(),
                        event.getEventType(),
                        event.getAggregateType(),
                        event.getAggregateId(),
                        event.getPayload(),
                        claimToken
                ))
                .toList();
    }
}