package com.smartcart.order_service.event;

import com.smartcart.order_service.dto.response.ClaimedOutboxEvent;

public interface OutboxEventPublisher {

    void publish(ClaimedOutboxEvent event);
}