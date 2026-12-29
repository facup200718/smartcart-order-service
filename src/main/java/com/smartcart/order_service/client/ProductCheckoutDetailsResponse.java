package com.smartcart.order_service.client;

import java.math.BigDecimal;
import java.util.UUID;

public record ProductCheckoutDetailsResponse(
		UUID productId,
		String name,
		BigDecimal unitPrice,
		String currency,
		int quantity,
		ProductStatus status
) {
}
