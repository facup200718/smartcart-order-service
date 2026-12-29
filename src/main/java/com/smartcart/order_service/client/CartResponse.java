package com.smartcart.order_service.client;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CartResponse(
		UUID id,
		UUID userId,
		List<CartItemResponse> items,
		Instant createdAt,
		Instant updatedAt
) {
	public CartResponse {
		items = items == null ? null : List.copyOf(items);
	}
}
