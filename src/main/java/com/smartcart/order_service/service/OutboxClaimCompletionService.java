package com.smartcart.order_service.service;

import com.smartcart.order_service.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class OutboxClaimCompletionService {

    private final OutboxEventRepository outboxEventRepository;

    public OutboxClaimCompletionService(
            OutboxEventRepository outboxEventRepository
    ) {
        this.outboxEventRepository = outboxEventRepository;
    }

    @Transactional
    public boolean markAsPublished(UUID eventId, UUID claimToken) {
        int updatedRows = outboxEventRepository.markAsPublished(
                eventId,
                claimToken,
                Instant.now()
        );

        return updatedRows == 1;
    }

    @Transactional
    public boolean releaseClaim(UUID eventId, UUID claimToken) {
        int updatedRows = outboxEventRepository.releaseClaim(
                eventId,
                claimToken
        );

        return updatedRows == 1;
    }
}