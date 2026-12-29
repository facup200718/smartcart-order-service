package com.smartcart.order_service.dto.response;

import tools.jackson.databind.JsonNode;

import java.util.UUID;

public record ClaimedOutboxEvent(
        UUID id,
        String eventType,
        String aggregateType,
        UUID aggregateId,
        JsonNode payload,
        UUID claimToken
) {
    public ClaimedOutboxEvent {
        payload = payload.deepCopy();
    }

    @Override
    public JsonNode payload() {
        return payload.deepCopy();
    }
}