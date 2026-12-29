package com.smartcart.order_service.enums;

public enum OrderStatus {
	PENDING,
	RESERVING_INVENTORY,
	VALIDATING_PRICE,
	CONFIRMED,
	REJECTED,
	PRICE_CHANGED,
	VALIDATION_FAILED
}
