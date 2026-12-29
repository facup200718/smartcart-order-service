package com.smartcart.order_service.client;

import java.util.List;
import java.util.UUID;

public record ProductCheckoutDetailsRequest(List<Item> items) {
	public ProductCheckoutDetailsRequest {
		items = List.copyOf(items);
	}

	public record Item(UUID productId, int quantity) {
	}
}
