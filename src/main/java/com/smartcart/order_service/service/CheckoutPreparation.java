package com.smartcart.order_service.service;

import com.smartcart.order_service.client.CartResponse;
import com.smartcart.order_service.client.ProductCheckoutDetailsResponse;

import java.util.List;

public record CheckoutPreparation(
		CartResponse cart,
		List<ProductCheckoutDetailsResponse> productDetails
) {
	public CheckoutPreparation {
		productDetails = List.copyOf(productDetails);
	}
}
