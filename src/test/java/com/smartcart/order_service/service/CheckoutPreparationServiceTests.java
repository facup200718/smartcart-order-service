package com.smartcart.order_service.service;

import com.smartcart.order_service.client.CartItemResponse;
import com.smartcart.order_service.client.CartResponse;
import com.smartcart.order_service.client.CartServiceClient;
import com.smartcart.order_service.client.ProductCheckoutDetailsRequest;
import com.smartcart.order_service.client.ProductCheckoutDetailsResponse;
import com.smartcart.order_service.client.ProductServiceClient;
import com.smartcart.order_service.client.ProductStatus;
import com.smartcart.order_service.exception.DownstreamContractException;
import com.smartcart.order_service.exception.MixedCurrencyCartException;
import com.smartcart.order_service.exception.ProductUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CheckoutPreparationServiceTests {

	private final CartServiceClient cartServiceClient = mock(CartServiceClient.class);
	private final ProductServiceClient productServiceClient = mock(ProductServiceClient.class);
	private final CheckoutPreparationService checkoutPreparationService =
			new CheckoutPreparationService(cartServiceClient, productServiceClient);

	private UUID cartId;
	private UUID productId;
	private CartResponse cart;
	private ProductCheckoutDetailsRequest productRequest;

	@BeforeEach
	void setUp() {
		cartId = UUID.randomUUID();
		productId = UUID.randomUUID();
		cart = new CartResponse(
				cartId,
				null,
				List.of(new CartItemResponse(productId, 2)),
				Instant.parse("2026-12-22T10:00:00Z"),
				Instant.parse("2026-12-22T10:05:00Z")
		);
		productRequest = new ProductCheckoutDetailsRequest(
				List.of(new ProductCheckoutDetailsRequest.Item(productId, 2))
		);
		when(cartServiceClient.getCart(cartId)).thenReturn(cart);
	}

	@Test
	void preparesCheckoutByRetrievingCartAndRequestingProductDetails() {
		ProductCheckoutDetailsResponse product = product(
				productId,
				2,
				ProductStatus.ACTIVE,
				"USD"
		);
		when(productServiceClient.getCheckoutDetails(productRequest)).thenReturn(List.of(product));

		CheckoutPreparation result = checkoutPreparationService.prepare(cartId);

		assertEquals(cart, result.cart());
		assertNull(result.cart().userId());
		assertEquals(List.of(product), result.productDetails());
		verify(cartServiceClient).getCart(cartId);
		verify(productServiceClient).getCheckoutDetails(productRequest);
	}

	@Test
	void rejectsInactiveProducts() {
		when(productServiceClient.getCheckoutDetails(productRequest)).thenReturn(List.of(
				product(productId, 2, ProductStatus.INACTIVE, null)
		));

		ProductUnavailableException exception = assertThrows(
				ProductUnavailableException.class,
				() -> checkoutPreparationService.prepare(cartId)
		);

		assertEquals(productId, exception.getProductId());
		assertEquals(ProductStatus.INACTIVE, exception.getStatus());
	}

	@Test
	void rejectsProductsNotFoundByProductService() {
		when(productServiceClient.getCheckoutDetails(productRequest)).thenReturn(List.of(
				product(productId, 2, ProductStatus.NOT_FOUND, null)
		));

		ProductUnavailableException exception = assertThrows(
				ProductUnavailableException.class,
				() -> checkoutPreparationService.prepare(cartId)
		);

		assertEquals(ProductStatus.NOT_FOUND, exception.getStatus());
	}

	@Test
	void rejectsProductResponseThatDoesNotMatchRequestedProductAndQuantity() {
		when(productServiceClient.getCheckoutDetails(productRequest)).thenReturn(List.of(
				product(UUID.randomUUID(), 1, ProductStatus.ACTIVE, "USD")
		));

		assertThrows(
				DownstreamContractException.class,
				() -> checkoutPreparationService.prepare(cartId)
		);
	}

	@Test
	void rejectsMixedCurrencyProductDetails() {
		UUID secondProductId = UUID.randomUUID();
		CartResponse twoItemCart = new CartResponse(
				cartId,
				UUID.randomUUID(),
				List.of(
						new CartItemResponse(productId, 1),
						new CartItemResponse(secondProductId, 1)
				),
				cart.createdAt(),
				cart.updatedAt()
		);
		ProductCheckoutDetailsRequest twoItemRequest = new ProductCheckoutDetailsRequest(
				List.of(
						new ProductCheckoutDetailsRequest.Item(productId, 1),
						new ProductCheckoutDetailsRequest.Item(secondProductId, 1)
				)
		);
		when(cartServiceClient.getCart(cartId)).thenReturn(twoItemCart);
		when(productServiceClient.getCheckoutDetails(twoItemRequest)).thenReturn(List.of(
				product(productId, 1, ProductStatus.ACTIVE, "USD"),
				product(secondProductId, 1, ProductStatus.ACTIVE, "EUR")
		));

		assertThrows(
				MixedCurrencyCartException.class,
				() -> checkoutPreparationService.prepare(cartId)
		);
	}

	private ProductCheckoutDetailsResponse product(
			UUID id,
			int quantity,
			ProductStatus status,
			String currency
	) {
		return new ProductCheckoutDetailsResponse(
				id,
				status == ProductStatus.ACTIVE ? "Product" : null,
				status == ProductStatus.ACTIVE ? new BigDecimal("9.9900") : null,
				currency,
				quantity,
				status
		);
	}
}
