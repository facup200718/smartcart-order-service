package com.smartcart.order_service.service;

import com.smartcart.order_service.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxClaimCompletionServiceTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    private OutboxClaimCompletionService service;

    @BeforeEach
    void setUp() {
        service = new OutboxClaimCompletionService(outboxEventRepository);
    }

    @Test
    void markAsPublishedShouldReturnTrueWhenClaimMatches() {
        UUID eventId = UUID.randomUUID();
        UUID claimToken = UUID.randomUUID();

        when(outboxEventRepository.markAsPublished(
                eq(eventId),
                eq(claimToken),
                any(Instant.class)
        )).thenReturn(1);

        boolean result = service.markAsPublished(eventId, claimToken);

        assertTrue(result);

        verify(outboxEventRepository).markAsPublished(
                eq(eventId),
                eq(claimToken),
                any(Instant.class)
        );
    }

    @Test
    void markAsPublishedShouldReturnFalseWhenClaimDoesNotMatch() {
        UUID eventId = UUID.randomUUID();
        UUID claimToken = UUID.randomUUID();

        when(outboxEventRepository.markAsPublished(
                eq(eventId),
                eq(claimToken),
                any(Instant.class)
        )).thenReturn(0);

        boolean result = service.markAsPublished(eventId, claimToken);

        assertFalse(result);
    }

    @Test
    void releaseClaimShouldReturnTrueWhenClaimMatches() {
        UUID eventId = UUID.randomUUID();
        UUID claimToken = UUID.randomUUID();

        when(outboxEventRepository.releaseClaim(eventId, claimToken))
                .thenReturn(1);

        boolean result = service.releaseClaim(eventId, claimToken);

        assertTrue(result);

        verify(outboxEventRepository).releaseClaim(eventId, claimToken);
    }

    @Test
    void releaseClaimShouldReturnFalseWhenClaimDoesNotMatch() {
        UUID eventId = UUID.randomUUID();
        UUID claimToken = UUID.randomUUID();

        when(outboxEventRepository.releaseClaim(eventId, claimToken))
                .thenReturn(0);

        boolean result = service.releaseClaim(eventId, claimToken);

        assertFalse(result);

        verify(outboxEventRepository).releaseClaim(eventId, claimToken);
    }
}