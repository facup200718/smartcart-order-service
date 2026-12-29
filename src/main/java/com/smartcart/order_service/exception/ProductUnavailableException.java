package com.smartcart.order_service.exception;

import com.smartcart.order_service.client.ProductStatus;

import java.util.UUID;

public class ProductUnavailableException extends RuntimeException {

	private final UUID productId;
	private final ProductStatus status;

	public ProductUnavailableException(UUID productId, ProductStatus status) {
		super("Product " + productId + " has checkout status " + status);
		this.productId = productId;
		this.status = status;
	}

	public UUID getProductId() {
		return productId;
	}

	public ProductStatus getStatus() {
		return status;
	}
}
