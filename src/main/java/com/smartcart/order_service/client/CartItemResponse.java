package com.smartcart.order_service.client;

import java.util.UUID;

public record CartItemResponse(
		UUID productId,
		int quantity
) {
}
