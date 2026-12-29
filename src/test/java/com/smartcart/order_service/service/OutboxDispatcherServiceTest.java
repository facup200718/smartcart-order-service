package com.smartcart.order_service.service;

import com.smartcart.order_service.dto.response.ClaimedOutboxEvent;
import com.smartcart.order_service.event.OutboxEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OutboxDispatcherServiceTest {

    private OutboxClaimService claimService;
    private OutboxClaimCompletionService completionService;
    private OutboxEventPublisher publisher;

    private OutboxDispatcherService dispatcher;

    @BeforeEach
    void setUp() {
        claimService = mock(OutboxClaimService.class);
        completionService = mock(OutboxClaimCompletionService.class);
        publisher = mock(OutboxEventPublisher.class);

        dispatcher = new OutboxDispatcherService(
                claimService,
                completionService,
                publisher,
                50
        );
    }

    @Test
    void shouldPublishAndCompleteClaimedEvents() {
        ClaimedOutboxEvent event = createEvent();

        when(claimService.claimEvents(50))
                .thenReturn(List.of(event));

        when(completionService.markAsPublished(
                event.id(),
                event.claimToken()
        )).thenReturn(true);

        int result = dispatcher.dispatchPendingEvents();

        assertEquals(1, result);

        verify(publisher).publish(event);

        verify(completionService).markAsPublished(
                event.id(),
                event.claimToken()
        );

        verify(completionService, never())
                .releaseClaim(any(), any());
    }

    @Test
    void shouldReleaseClaimWhenPublishingFails() {
        ClaimedOutboxEvent event = createEvent();

        when(claimService.claimEvents(50))
                .thenReturn(List.of(event));

        doThrow(new RuntimeException("Kafka unavailable"))
                .when(publisher).publish(event);

        when(completionService.releaseClaim(
                event.id(),
                event.claimToken()
        )).thenReturn(true);

        int result = dispatcher.dispatchPendingEvents();

        assertEquals(0, result);

        verify(completionService).releaseClaim(
                event.id(),
                event.claimToken()
        );

        verify(completionService, never())
                .markAsPublished(any(), any());
    }

    @Test
    void shouldNotCountEventWhenClaimCompletionFails() {
        ClaimedOutboxEvent event = createEvent();

        when(claimService.claimEvents(50))
                .thenReturn(List.of(event));

        when(completionService.markAsPublished(
                event.id(),
                event.claimToken()
        )).thenReturn(false);

        int result = dispatcher.dispatchPendingEvents();

        assertEquals(0, result);

        verify(publisher).publish(event);
    }

    @Test
    void shouldReturnZeroWhenThereAreNoPendingEvents() {
        when(claimService.claimEvents(50))
                .thenReturn(List.of());

        int result = dispatcher.dispatchPendingEvents();

        assertEquals(0, result);

        verifyNoInteractions(publisher);
    }

    private ClaimedOutboxEvent createEvent() {
        return new ClaimedOutboxEvent(
                UUID.randomUUID(),
                "order.created",
                "ORDER",
                UUID.randomUUID(),
                mock(tools.jackson.databind.JsonNode.class),
                UUID.randomUUID()
        );
    }
}