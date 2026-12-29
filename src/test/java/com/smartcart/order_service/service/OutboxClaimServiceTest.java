package com.smartcart.order_service.service;

import com.smartcart.order_service.dto.response.ClaimedOutboxEvent;
import com.smartcart.order_service.entity.OutboxEvent;
import com.smartcart.order_service.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxClaimServiceTest {

    @Mock
    private OutboxEventRepository repository;

    private OutboxClaimService service;

    @BeforeEach
    void setUp() {
        service = new OutboxClaimService(
                repository,
                Duration.ofMinutes(2)
        );
    }

    @Test
    void claimEventsShouldRejectInvalidBatchSize() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.claimEvents(0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.claimEvents(-1)
        );

        verifyNoInteractions(repository);
    }

    @Test
    void claimEventsShouldReturnEmptyListWhenNoEventsAreAvailable() {
        when(repository.findEventsToClaim(any(Instant.class), eq(10)))
                .thenReturn(List.of());

        List<ClaimedOutboxEvent> result = service.claimEvents(10);

        assertTrue(result.isEmpty());

        verify(repository).findEventsToClaim(
                any(Instant.class),
                eq(10)
        );

        verify(repository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void claimEventsShouldAssignSameTokenToAllEvents() {
        OutboxEvent firstEvent = mock(OutboxEvent.class);
        OutboxEvent secondEvent = mock(OutboxEvent.class);

        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        UUID firstAggregateId = UUID.randomUUID();
        UUID secondAggregateId = UUID.randomUUID();

        JsonNode firstPayload = mock(JsonNode.class);
        JsonNode secondPayload = mock(JsonNode.class);

        when(firstEvent.getId()).thenReturn(firstId);
        when(firstEvent.getEventType()).thenReturn("order.created");
        when(firstEvent.getAggregateType()).thenReturn("ORDER");
        when(firstEvent.getAggregateId()).thenReturn(firstAggregateId);
        when(firstEvent.getPayload()).thenReturn(firstPayload);

        when(secondEvent.getId()).thenReturn(secondId);
        when(secondEvent.getEventType()).thenReturn("order.created");
        when(secondEvent.getAggregateType()).thenReturn("ORDER");
        when(secondEvent.getAggregateId()).thenReturn(secondAggregateId);
        when(secondEvent.getPayload()).thenReturn(secondPayload);

        when(firstPayload.deepCopy()).thenReturn(firstPayload);
        when(secondPayload.deepCopy()).thenReturn(secondPayload);

        when(repository.findEventsToClaim(any(Instant.class), eq(2)))
                .thenReturn(List.of(firstEvent, secondEvent));

        List<ClaimedOutboxEvent> result = service.claimEvents(2);

        assertEquals(2, result.size());

        ArgumentCaptor<UUID> tokenCaptor =
                ArgumentCaptor.forClass(UUID.class);

        ArgumentCaptor<Instant> instantCaptor =
                ArgumentCaptor.forClass(Instant.class);

        verify(firstEvent).claim(
                tokenCaptor.capture(),
                instantCaptor.capture()
        );

        verify(secondEvent).claim(
                tokenCaptor.capture(),
                instantCaptor.capture()
        );

        UUID firstToken = tokenCaptor.getAllValues().get(0);
        UUID secondToken = tokenCaptor.getAllValues().get(1);

        assertNotNull(firstToken);
        assertEquals(firstToken, secondToken);

        assertEquals(
                instantCaptor.getAllValues().get(0),
                instantCaptor.getAllValues().get(1)
        );

        assertEquals(firstId, result.get(0).id());
        assertEquals(secondId, result.get(1).id());

        assertEquals(firstToken, result.get(0).claimToken());
        assertEquals(firstToken, result.get(1).claimToken());

        assertEquals("order.created", result.get(0).eventType());
        assertEquals("ORDER", result.get(0).aggregateType());

        verify(repository).saveAllAndFlush(List.of(firstEvent, secondEvent));
    }

    @Test
    void claimEventsShouldPassConfiguredLeaseExpiration() {
        when(repository.findEventsToClaim(any(Instant.class), eq(5)))
                .thenReturn(List.of());

        Instant beforeCall = Instant.now();

        service.claimEvents(5);

        Instant afterCall = Instant.now();

        ArgumentCaptor<Instant> expirationCaptor =
                ArgumentCaptor.forClass(Instant.class);

        verify(repository).findEventsToClaim(
                expirationCaptor.capture(),
                eq(5)
        );

        Instant expiration = expirationCaptor.getValue();

        assertFalse(expiration.isBefore(
                beforeCall.minus(Duration.ofMinutes(2)).minusSeconds(1)
        ));

        assertFalse(expiration.isAfter(
                afterCall.minus(Duration.ofMinutes(2)).plusSeconds(1)
        ));
    }
}