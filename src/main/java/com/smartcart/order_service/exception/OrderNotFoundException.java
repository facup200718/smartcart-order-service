package com.smartcart.order_service.exception;

import java.util.UUID;

public class OrderNotFoundException extends RuntimeException {

	public OrderNotFoundException(UUID orderId) {
		super("Order with id " + orderId + " was not found");
	}
}
