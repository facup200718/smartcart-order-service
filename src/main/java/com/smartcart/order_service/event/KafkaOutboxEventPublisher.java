
package com.smartcart.order_service.event;

import com.smartcart.order_service.dto.response.ClaimedOutboxEvent;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@ConditionalOnProperty(
        prefix = "smartcart.kafka",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class KafkaOutboxEventPublisher implements OutboxEventPublisher {

    private final KafkaTemplate<Object, Object> kafkaTemplate;
    private final String topic;
    private final long publishTimeoutMillis;

    public KafkaOutboxEventPublisher(
            KafkaTemplate<Object, Object> kafkaTemplate,
            @Value("${outbox.topic.order-created}") String topic,
            @Value("${outbox.publish-timeout:PT30S}")
            java.time.Duration publishTimeout
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.publishTimeoutMillis = publishTimeout.toMillis();
    }

    @Override
    public void publish(ClaimedOutboxEvent event) {
        ProducerRecord<Object, Object> record =
                new ProducerRecord<>(
                        topic,
                        event.aggregateId().toString(),
                        event.payload()
                );

        record.headers().add(new RecordHeader(
                "event-id",
                event.id().toString().getBytes(StandardCharsets.UTF_8)
        ));

        record.headers().add(new RecordHeader(
                "event-type",
                event.eventType().getBytes(StandardCharsets.UTF_8)
        ));

        record.headers().add(new RecordHeader(
                "aggregate-type",
                event.aggregateType().getBytes(StandardCharsets.UTF_8)
        ));

        try {
            SendResult<Object, Object> result =
                    kafkaTemplate.send(record).get(
                            publishTimeoutMillis,
                            TimeUnit.MILLISECONDS
                    );

            if (result == null) {
                throw new IllegalStateException(
                        "Kafka returned an empty send result"
                );
            }

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Kafka publication was interrupted",
                    exception
            );

        } catch (ExecutionException | TimeoutException exception) {
            throw new IllegalStateException(
                    "Failed to publish outbox event " + event.id(),
                    exception
            );
        }
    }
}
