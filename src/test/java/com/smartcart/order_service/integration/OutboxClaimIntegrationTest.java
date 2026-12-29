
package com.smartcart.order_service.integration;

import com.smartcart.order_service.dto.response.ClaimedOutboxEvent;
import com.smartcart.order_service.entity.OutboxEvent;
import com.smartcart.order_service.repository.OutboxEventRepository;
import com.smartcart.order_service.service.OutboxClaimCompletionService;
import com.smartcart.order_service.service.OutboxClaimService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@SpringBootTest(properties = {
        "smartcart.kafka.enabled=false"
})
class OutboxClaimIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("smartcart_order_test")
                    .withUsername("smartcart")
                    .withPassword("smartcart_test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private OutboxClaimService outboxClaimService;

    @Autowired
    private OutboxClaimCompletionService completionService;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void cleanDatabase() {
        outboxEventRepository.deleteAll();
    }

    @Test
    void concurrentClaimsShouldNotReturnDuplicateEvents() throws Exception {
        for (int i = 0; i < 10; i++) {
            outboxEventRepository.saveAndFlush(createEvent());
        }

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Future<List<ClaimedOutboxEvent>> firstFuture =
                    executor.submit(() -> {
                        ready.countDown();
                        start.await();
                        return outboxClaimService.claimEvents(5);
                    });

            Future<List<ClaimedOutboxEvent>> secondFuture =
                    executor.submit(() -> {
                        ready.countDown();
                        start.await();
                        return outboxClaimService.claimEvents(5);
                    });

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<ClaimedOutboxEvent> firstBatch =
                    firstFuture.get(30, TimeUnit.SECONDS);

            List<ClaimedOutboxEvent> secondBatch =
                    secondFuture.get(30, TimeUnit.SECONDS);

            assertEquals(5, firstBatch.size());
            assertEquals(5, secondBatch.size());

            Set<UUID> firstIds = firstBatch.stream()
                    .map(ClaimedOutboxEvent::id)
                    .collect(java.util.stream.Collectors.toSet());

            Set<UUID> secondIds = secondBatch.stream()
                    .map(ClaimedOutboxEvent::id)
                    .collect(java.util.stream.Collectors.toSet());

            Set<UUID> intersection = new HashSet<>(firstIds);
            intersection.retainAll(secondIds);

            assertTrue(intersection.isEmpty(),
                    "Concurrent batches must not contain duplicate events");

            Set<UUID> allIds = new HashSet<>(firstIds);
            allIds.addAll(secondIds);

            assertEquals(10, allIds.size());

        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void expiredClaimShouldBeAvailableAgain() {
        UUID previousToken = UUID.randomUUID();

        OutboxEvent event = createEvent();
        event.claim(
                previousToken,
                Instant.now().minus(Duration.ofMinutes(5))
        );

        outboxEventRepository.saveAndFlush(event);

        List<ClaimedOutboxEvent> claimedEvents =
                outboxClaimService.claimEvents(10);

        assertEquals(1, claimedEvents.size());

        ClaimedOutboxEvent reclaimed = claimedEvents.get(0);

        assertEquals(event.getId(), reclaimed.id());
        assertNotEquals(previousToken, reclaimed.claimToken());
    }

    @Test
    void previousClaimTokenShouldNotCompleteReclaimedEvent() {
        UUID previousToken = UUID.randomUUID();

        OutboxEvent event = createEvent();
        event.claim(
                previousToken,
                Instant.now().minus(Duration.ofMinutes(5))
        );

        outboxEventRepository.saveAndFlush(event);

        List<ClaimedOutboxEvent> reclaimedEvents =
                outboxClaimService.claimEvents(10);

        assertEquals(1, reclaimedEvents.size());

        ClaimedOutboxEvent reclaimed = reclaimedEvents.get(0);

        assertFalse(completionService.markAsPublished(
                reclaimed.id(),
                previousToken
        ));

        assertTrue(completionService.markAsPublished(
                reclaimed.id(),
                reclaimed.claimToken()
        ));
    }

    @Test
    void releasedClaimShouldBeAvailableAgain() {
        OutboxEvent event = createEvent();
        outboxEventRepository.saveAndFlush(event);

        List<ClaimedOutboxEvent> firstClaim =
                outboxClaimService.claimEvents(10);

        assertEquals(1, firstClaim.size());

        ClaimedOutboxEvent claimed = firstClaim.get(0);

        assertTrue(completionService.releaseClaim(
                claimed.id(),
                claimed.claimToken()
        ));

        List<ClaimedOutboxEvent> secondClaim =
                outboxClaimService.claimEvents(10);

        assertEquals(1, secondClaim.size());
        assertEquals(claimed.id(), secondClaim.get(0).id());
        assertNotEquals(
                claimed.claimToken(),
                secondClaim.get(0).claimToken()
        );
    }

    private OutboxEvent createEvent() {
        return new OutboxEvent(
                "order.created",
                "ORDER",
                UUID.randomUUID(),
                objectMapper.createObjectNode()
                        .put("orderId", UUID.randomUUID().toString())
        );
    }
}
