package com.smartcart.order_service.service;

import com.smartcart.order_service.dto.response.ClaimedOutboxEvent;
import com.smartcart.order_service.event.OutboxEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Service
@ConditionalOnProperty(
        prefix = "smartcart.kafka",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class OutboxDispatcherService {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxDispatcherService.class);

    private final OutboxClaimService claimService;
    private final OutboxClaimCompletionService completionService;
    private final OutboxEventPublisher publisher;
    private final int batchSize;

    public OutboxDispatcherService(
            OutboxClaimService claimService,
            OutboxClaimCompletionService completionService,
            OutboxEventPublisher publisher,
            @Value("${outbox.batch-size:50}") int batchSize
    ) {
        if (batchSize < 1) {
            throw new IllegalArgumentException(
                    "Outbox batch size must be greater than zero"
            );
        }

        this.claimService = claimService;
        this.completionService = completionService;
        this.publisher = publisher;
        this.batchSize = batchSize;
    }

    public int dispatchPendingEvents() {
        List<ClaimedOutboxEvent> events =
                claimService.claimEvents(batchSize);

        int publishedCount = 0;

        for (ClaimedOutboxEvent event : events) {
            try {
                publisher.publish(event);

                boolean completed = completionService.markAsPublished(
                        event.id(),
                        event.claimToken()
                );

                if (completed) {
                    publishedCount++;
                } else {
                    log.warn(
                            "Event {} was published but its claim could not be completed",
                            event.id()
                    );
                }

            } catch (RuntimeException exception) {
                log.error(
                        "Failed to publish outbox event {}",
                        event.id(),
                        exception
                );

                boolean released = completionService.releaseClaim(
                        event.id(),
                        event.claimToken()
                );

                if (!released) {
                    log.warn(
                            "Could not release claim for outbox event {}",
                            event.id()
                    );
                }
            }
        }

        return publishedCount;
    }
}