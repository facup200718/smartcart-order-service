
package com.smartcart.order_service.event;

import com.smartcart.order_service.dto.response.ClaimedOutboxEvent;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class KafkaOutboxEventPublisherTest {

    private KafkaTemplate<Object, Object> kafkaTemplate;
    private KafkaOutboxEventPublisher publisher;

    private JsonNode validPayload() {
        return JsonNodeFactory.instance.objectNode()
                .put("orderId", UUID.randomUUID().toString())
                .put("itemsCount", 1);
    }

    @BeforeEach
    void setUp() {
        kafkaTemplate = mock(KafkaTemplate.class);

        publisher = new KafkaOutboxEventPublisher(
                kafkaTemplate,
                "smartcart.order.created.v1",
                Duration.ofSeconds(30)
        );
    }

    @Test
    void shouldPublishEventWithExpectedTopicKeyAndHeaders() {
        ClaimedOutboxEvent event = createEvent();

        SendResult<Object, Object> sendResult = mock(SendResult.class);

        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        assertDoesNotThrow(() -> publisher.publish(event));

        var captor = org.mockito.ArgumentCaptor.forClass(
                ProducerRecord.class
        );

        verify(kafkaTemplate).send(captor.capture());

        ProducerRecord<?, ?> record = captor.getValue();

        assertEquals("smartcart.order.created.v1", record.topic());
        assertEquals(event.aggregateId().toString(), record.key());
        assertEquals(event.payload(), record.value());

        assertEquals(
                event.id().toString(),
                new String(
                        record.headers().lastHeader("event-id").value(),
                        StandardCharsets.UTF_8
                )
        );

        assertEquals(
                event.eventType(),
                new String(
                        record.headers().lastHeader("event-type").value(),
                        StandardCharsets.UTF_8
                )
        );
    }

    @Test
    void shouldThrowWhenKafkaPublicationFails() {
        ClaimedOutboxEvent event = createEvent();

        CompletableFuture<SendResult<Object, Object>> failedFuture =
                new CompletableFuture<>();

        failedFuture.completeExceptionally(
                new RuntimeException("Kafka unavailable")
        );

        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(failedFuture);

        assertThrows(
                IllegalStateException.class,
                () -> publisher.publish(event)
        );
    }

    @Test
    void shouldThrowWhenKafkaPublicationTimesOut() {
        ClaimedOutboxEvent event = createEvent();

        CompletableFuture<SendResult<Object, Object>> pendingFuture =
                new CompletableFuture<>();

        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(pendingFuture);

        KafkaOutboxEventPublisher shortTimeoutPublisher =
                new KafkaOutboxEventPublisher(
                        kafkaTemplate,
                        "smartcart.order.created.v1",
                        Duration.ofMillis(1)
                );

        assertThrows(
                IllegalStateException.class,
                () -> shortTimeoutPublisher.publish(event)
        );

        pendingFuture.cancel(true);
    }

    private ClaimedOutboxEvent createEvent() {
        return new ClaimedOutboxEvent(
                UUID.randomUUID(),
                "order.created",
                "ORDER",
                UUID.randomUUID(),
                validPayload(),
                UUID.randomUUID()
        );
    }
}
