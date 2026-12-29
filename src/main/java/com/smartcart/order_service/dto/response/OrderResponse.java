package com.smartcart.order_service.dto.response;

import com.smartcart.order_service.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
		UUID id,
		UUID userId,
		OrderStatus status,
		String currency,
		BigDecimal totalAmount,
		UUID inventoryReservationId,
		List<OrderItemResponse> items,
		Instant createdAt,
		Instant updatedAt
) {
	public OrderResponse {
		items = List.copyOf(items);
	}
}
