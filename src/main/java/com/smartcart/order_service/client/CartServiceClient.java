package com.smartcart.order_service.client;

import com.smartcart.order_service.exception.DownstreamContractException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Objects;
import java.util.UUID;

@Component
public class CartServiceClient {

	private static final String SERVICE_NAME = "Cart Service";

	private final RestClient restClient;

	public CartServiceClient(
			RestClient.Builder restClientBuilder,
			@Value("${smartcart.clients.cart.base-url}") String baseUrl
	) {
		this.restClient = restClientBuilder.clone()
				.baseUrl(baseUrl)
				.build();
	}

	public CartResponse getCart(UUID cartId) {
		Objects.requireNonNull(cartId, "cartId");

		CartResponse cart = DownstreamCall.execute(
				SERVICE_NAME,
				() -> restClient.get()
						.uri("/api/v1/carts/{cartId}", cartId)
						.retrieve()
						.body(CartResponse.class)
		);
		if (cart == null) {
			throw new DownstreamContractException(SERVICE_NAME + " returned an empty cart response");
		}
		return cart;
	}
}
