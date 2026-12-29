package com.smartcart.order_service.service;

import com.smartcart.order_service.client.CartItemResponse;
import com.smartcart.order_service.client.CartResponse;
import com.smartcart.order_service.client.ProductCheckoutDetailsResponse;
import com.smartcart.order_service.client.ProductStatus;
import com.smartcart.order_service.entity.Order;
import com.smartcart.order_service.entity.OutboxEvent;
import com.smartcart.order_service.event.OrderCreatedEvent;
import com.smartcart.order_service.enums.OrderStatus;
import com.smartcart.order_service.repository.OutboxEventRepository;
import com.smartcart.order_service.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderCreationServiceTests {

	private final OrderRepository orderRepository = mock(OrderRepository.class);
	private final OutboxEventRepository outboxEventRepository = mock(OutboxEventRepository.class);
	private final OrderCreationService orderCreationService =
			new OrderCreationService(orderRepository, outboxEventRepository);

	@BeforeEach
	void setUp() {
		when(orderRepository.saveAndFlush(any(Order.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		when(outboxEventRepository.saveAndFlush(any(OutboxEvent.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void createsOrderWithMultipleProductSnapshotsAndRoundedTotal() {
		UUID userId = UUID.randomUUID();
		UUID firstProductId = UUID.randomUUID();
		UUID secondProductId = UUID.randomUUID();
		CheckoutPreparation preparation = preparation(
				userId,
				List.of(
						product(firstProductId, "First product", "1.0050", 1, "USD"),
						product(secondProductId, "Second product", "2.0000", 2, "USD")
				)
		);
		Order order = orderCreationService.createOrder(preparation);

		assertEquals(userId, order.getUserId());
		assertEquals("USD", order.getCurrencyCode());
		assertEquals(OrderStatus.PENDING, order.getStatus());
		assertEquals(new BigDecimal("5.0100"), order.getTotalAmount());
		assertEquals(2, order.getItems().size());
		assertEquals(firstProductId, order.getItems().get(0).getProductId());
		assertEquals("First product", order.getItems().get(0).getProductNameSnapshot());
		assertEquals(new BigDecimal("1.0050"), order.getItems().get(0).getUnitPriceSnapshot());
		assertEquals(1, order.getItems().get(0).getQuantity());
		assertEquals(new BigDecimal("1.0050"), order.getItems().get(0).getLineSubtotal());
		assertEquals(secondProductId, order.getItems().get(1).getProductId());
		assertEquals("Second product", order.getItems().get(1).getProductNameSnapshot());
		assertEquals(new BigDecimal("2.0000"), order.getItems().get(1).getUnitPriceSnapshot());
		assertEquals(2, order.getItems().get(1).getQuantity());
		assertEquals(new BigDecimal("4.0000"), order.getItems().get(1).getLineSubtotal());
		verify(orderRepository).saveAndFlush(order);

		var outboxCaptor = forClass(OutboxEvent.class);
		verify(outboxEventRepository).saveAndFlush(outboxCaptor.capture());
		OutboxEvent outboxEvent = outboxCaptor.getValue();
		assertEquals(OrderCreatedEvent.EVENT_TYPE, outboxEvent.getEventType());
		assertEquals(OrderCreatedEvent.AGGREGATE_TYPE, outboxEvent.getAggregateType());
		assertEquals(order.getId(), outboxEvent.getAggregateId());
		assertEquals(order.getId().toString(), outboxEvent.getPayload().path("orderId").asText());
		assertEquals(2, outboxEvent.getPayload().path("items").size());
		assertEquals(firstProductId.toString(),
				outboxEvent.getPayload().path("items").get(0).path("productId").asText());
		assertEquals(1, outboxEvent.getPayload().path("items").get(0).path("quantity").asInt());
		assertFalse(outboxEvent.getPayload().has("userId"));
		assertNull(outboxEvent.getPublishedAt());
	}

	@Test
	void createsGuestOrderWithNullUserId() {
		CheckoutPreparation preparation = preparation(
				null,
				List.of(product(UUID.randomUUID(), "Guest item", "10.0000", 1, "EUR"))
		);
		Order order = orderCreationService.createOrder(preparation);

		assertNull(order.getUserId());
		assertEquals("EUR", order.getCurrencyCode());
		assertEquals(OrderStatus.PENDING, order.getStatus());
		verify(outboxEventRepository).saveAndFlush(any(OutboxEvent.class));
	}

	@Test
	void roundsFinalAmountToTheCurrencyMinorUnit() {
		CheckoutPreparation preparation = preparation(
				null,
				List.of(product(UUID.randomUUID(), "Yen item", "1.5000", 1, "JPY"))
		);
		Order order = orderCreationService.createOrder(preparation);

		assertEquals(new BigDecimal("1.5000"), order.getItems().get(0).getLineSubtotal());
		assertEquals(new BigDecimal("2.0000"), order.getTotalAmount());
	}

	private CheckoutPreparation preparation(
			UUID userId,
			List<ProductCheckoutDetailsResponse> products
	) {
		CartResponse cart = new CartResponse(
				UUID.randomUUID(),
				userId,
				products.stream()
						.map(product -> new CartItemResponse(product.productId(), product.quantity()))
						.toList(),
				null,
				null
		);
		return new CheckoutPreparation(cart, products);
	}

	private ProductCheckoutDetailsResponse product(
			UUID productId,
			String name,
			String unitPrice,
			int quantity,
			String currency
	) {
		return new ProductCheckoutDetailsResponse(
				productId,
				name,
				new BigDecimal(unitPrice),
				currency,
				quantity,
				ProductStatus.ACTIVE
		);
	}
}
