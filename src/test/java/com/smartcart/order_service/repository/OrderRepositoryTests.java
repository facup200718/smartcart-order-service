package com.smartcart.order_service.repository;

import com.smartcart.order_service.client.CartItemResponse;
import com.smartcart.order_service.client.CartResponse;
import com.smartcart.order_service.client.ProductCheckoutDetailsResponse;
import com.smartcart.order_service.client.ProductStatus;
import com.smartcart.order_service.entity.Order;
import com.smartcart.order_service.entity.OrderItem;
import com.smartcart.order_service.entity.OutboxEvent;
import com.smartcart.order_service.event.OrderCreatedEvent;
import com.smartcart.order_service.enums.OrderStatus;
import com.smartcart.order_service.service.CheckoutPreparation;
import com.smartcart.order_service.service.OrderCreationService;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.transaction.TestTransaction;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@DataJpaTest(properties = {
		"spring.jpa.hibernate.ddl-auto=validate",
		"spring.jpa.properties.jakarta.persistence.validation.mode=none"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(OrderCreationService.class)
class OrderRepositoryTests {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer postgres =
			new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));

	@Autowired
	private OrderRepository orderRepository;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private OrderCreationService orderCreationService;

	@MockitoSpyBean
	private OutboxEventRepository outboxEventRepository;

	@Test
	void persistsOrderItemsStatusAndReservationReference() {
		UUID userId = UUID.randomUUID();
		UUID productId = UUID.randomUUID();
		UUID reservationId = UUID.randomUUID();
		Order order = new Order(userId, "USD");
		OrderItem item = new OrderItem(
				1,
				productId,
				"Smart display",
				new BigDecimal("19.9900"),
				2
		);
		order.addItem(item);
		order.setStatus(OrderStatus.VALIDATING_PRICE);
		order.setInventoryReservationId(reservationId);

		Order saved = orderRepository.saveAndFlush(order);
		UUID orderId = saved.getId();
		UUID itemId = item.getId();
		entityManager.clear();

		Order loaded = orderRepository.findById(orderId).orElseThrow();
		assertEquals(userId, loaded.getUserId());
		assertEquals(OrderStatus.VALIDATING_PRICE, loaded.getStatus());
		assertEquals(reservationId, loaded.getInventoryReservationId());
		assertNotNull(loaded.getCreatedAt());
		assertNotNull(loaded.getUpdatedAt());
		assertEquals(1, loaded.getItems().size());
		assertEquals(itemId, loaded.getItems().get(0).getId());
		assertEquals(productId, loaded.getItems().get(0).getProductId());
		assertEquals(new BigDecimal("39.9800"), loaded.getItems().get(0).getLineSubtotal());
		assertEquals(new BigDecimal("39.9800"), loaded.getTotalAmount());
	}

	@Test
	void calculatesIntermediateSubtotalAtFourPlacesAndRoundsFinalTotalHalfUp() {
		Order order = new Order(null, "USD");
		OrderItem item = new OrderItem(
				1,
				UUID.randomUUID(),
				"Precision item",
				new BigDecimal("1.0050"),
				1
		);
		order.addItem(item);

		assertEquals(new BigDecimal("1.0050"), item.getLineSubtotal());
		assertEquals(new BigDecimal("1.0100"), order.getTotalAmount());

		Order saved = orderRepository.saveAndFlush(order);
		entityManager.clear();
		Order loaded = orderRepository.findById(saved.getId()).orElseThrow();
		assertEquals(new BigDecimal("1.0100"), loaded.getTotalAmount());
		assertEquals(new BigDecimal("1.0050"), loaded.getItems().get(0).getUnitPriceSnapshot());
	}

	@Test
	void roundsFinalTotalToCurrencyMinorUnit() {
		Order order = new Order(null, "JPY");
		order.addItem(new OrderItem(
				1,
				UUID.randomUUID(),
				"Yen item",
				new BigDecimal("1.5000"),
				1
		));

		assertEquals(new BigDecimal("2.0000"), order.getTotalAmount());
	}

	@Test
	void supportsRepositoryCrudOperations() {
		Order order = new Order(null, "EUR");
		order.addItem(new OrderItem(
				1,
				UUID.randomUUID(),
				"Repository item",
				new BigDecimal("5.0000"),
				1
		));
		UUID id = orderRepository.saveAndFlush(order).getId();

		assertTrue(orderRepository.existsById(id));
		assertTrue(orderRepository.findById(id).isPresent());

		orderRepository.deleteById(id);
		orderRepository.flush();
		assertFalse(orderRepository.existsById(id));
	}

	@Test
	void requiredOrderItemFieldsAreValidated() {
		OrderItem invalid = new OrderItem(1, null, " ", null, null);
		Set<String> invalidProperties;
		try (ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory()) {
			var validator = validatorFactory.getValidator();
			invalidProperties = validator.validate(invalid).stream()
					.map(violation -> violation.getPropertyPath().toString())
					.collect(Collectors.toSet());
			assertFalse(validator.validateValue(Order.class, "status", null).isEmpty());
			assertFalse(validator.validateValue(Order.class, "currencyCode", null).isEmpty());
			assertFalse(validator.validateValue(Order.class, "totalAmount", null).isEmpty());
			assertTrue(validator.validateValue(Order.class, "userId", null).isEmpty());
		}

		assertTrue(invalidProperties.contains("productId"));
		assertTrue(invalidProperties.contains("productNameSnapshot"));
		assertTrue(invalidProperties.contains("unitPriceSnapshot"));
		assertTrue(invalidProperties.contains("quantity"));
	}

	@Test
	void rollsBackTheOrderWhenAnItemCannotBePersisted() {
		UUID cartId = UUID.randomUUID();
		UUID firstProductId = UUID.randomUUID();
		CheckoutPreparation preparation = new CheckoutPreparation(
				new CartResponse(
						cartId,
						null,
						List.of(new CartItemResponse(firstProductId, 1)),
						null,
						null
				),
				List.of(
						new ProductCheckoutDetailsResponse(
								firstProductId,
								"Valid item",
								new BigDecimal("5.0000"),
								"USD",
								1,
								ProductStatus.ACTIVE
						),
						new ProductCheckoutDetailsResponse(
								null,
								"Invalid item",
								new BigDecimal("6.0000"),
								"USD",
								1,
								ProductStatus.ACTIVE
						)
				)
		);
		long initialOrderCount = orderRepository.count();
		long initialOutboxCount = outboxEventRepository.count();

		assertThrows(
				DataIntegrityViolationException.class,
				() -> orderCreationService.createOrder(preparation)
		);
		TestTransaction.flagForRollback();
		TestTransaction.end();
		TestTransaction.start();

		assertEquals(initialOrderCount, orderRepository.count());
		assertEquals(initialOutboxCount, outboxEventRepository.count());
	}

	@Test
	void persistsGuestOrderAndUnpublishedOutboxEventAtomically() {
		UUID cartId = UUID.randomUUID();
		UUID productId = UUID.randomUUID();
		CheckoutPreparation preparation = new CheckoutPreparation(
				new CartResponse(
						cartId,
						null,
						List.of(new CartItemResponse(productId, 2)),
						null,
						null
				),
				List.of(new ProductCheckoutDetailsResponse(
						productId,
						"Outbox item",
						new BigDecimal("12.5000"),
						"USD",
						2,
						ProductStatus.ACTIVE
				))
		);

		Order savedOrder = orderCreationService.createOrder(preparation);
		List<OutboxEvent> unpublishedEvents = outboxEventRepository
				.findAllByPublishedAtIsNullOrderByCreatedAtAsc(PageRequest.of(0, 10));

		assertNull(savedOrder.getUserId());
		assertEquals(OrderStatus.PENDING, savedOrder.getStatus());
		assertEquals(1, unpublishedEvents.size());
		OutboxEvent event = unpublishedEvents.get(0);
		assertNotNull(event.getId());
		assertEquals(OrderCreatedEvent.EVENT_TYPE, event.getEventType());
		assertEquals(OrderCreatedEvent.AGGREGATE_TYPE, event.getAggregateType());
		assertEquals(savedOrder.getId(), event.getAggregateId());
		assertNotNull(event.getCreatedAt());
		assertNull(event.getPublishedAt());
		assertEquals(savedOrder.getId().toString(), event.getPayload().path("orderId").asText());
		assertEquals(1, event.getPayload().path("items").size());
		assertEquals(productId.toString(),
				event.getPayload().path("items").get(0).path("productId").asText());
		assertEquals(2, event.getPayload().path("items").get(0).path("quantity").asInt());
		assertFalse(event.getPayload().has("userId"));
	}

	@Test
	void rollsBackOrderWhenOutboxPersistenceFails() {
		UUID cartId = UUID.randomUUID();
		UUID productId = UUID.randomUUID();
		CheckoutPreparation preparation = new CheckoutPreparation(
				new CartResponse(
						cartId,
						UUID.randomUUID(),
						List.of(new CartItemResponse(productId, 1)),
						null,
						null
				),
				List.of(new ProductCheckoutDetailsResponse(
						productId,
						"Outbox failure item",
						new BigDecimal("5.0000"),
						"USD",
						1,
						ProductStatus.ACTIVE
				))
		);
		long initialOrderCount = orderRepository.count();
		long initialOutboxCount = outboxEventRepository.count();
		doThrow(new DataIntegrityViolationException("simulated outbox persistence failure"))
				.when(outboxEventRepository)
				.saveAndFlush(any(OutboxEvent.class));

		assertThrows(
				DataIntegrityViolationException.class,
				() -> orderCreationService.createOrder(preparation)
		);
		TestTransaction.flagForRollback();
		TestTransaction.end();
		TestTransaction.start();

		assertEquals(initialOrderCount, orderRepository.count());
		assertEquals(initialOutboxCount, outboxEventRepository.count());
	}
}
