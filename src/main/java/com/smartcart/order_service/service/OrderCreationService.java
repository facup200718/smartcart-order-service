package com.smartcart.order_service.service;

import com.smartcart.order_service.client.ProductCheckoutDetailsResponse;
import com.smartcart.order_service.client.ProductStatus;
import com.smartcart.order_service.entity.Order;
import com.smartcart.order_service.entity.OrderItem;
import com.smartcart.order_service.entity.OutboxEvent;
import com.smartcart.order_service.event.OrderCreatedEvent;
import com.smartcart.order_service.exception.MixedCurrencyCartException;
import com.smartcart.order_service.exception.ProductUnavailableException;
import com.smartcart.order_service.repository.OutboxEventRepository;
import com.smartcart.order_service.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class OrderCreationService {

	private final OrderRepository orderRepository;
	private final OutboxEventRepository outboxEventRepository;

	public OrderCreationService(
			OrderRepository orderRepository,
			OutboxEventRepository outboxEventRepository
	) {
		this.orderRepository = orderRepository;
		this.outboxEventRepository = outboxEventRepository;
	}

	@Transactional
	public Order createOrder(CheckoutPreparation preparation) {
		Objects.requireNonNull(preparation, "preparation");
		Objects.requireNonNull(preparation.cart(), "prepared cart");
		List<ProductCheckoutDetailsResponse> products = preparation.productDetails();
		if (products.isEmpty()) {
			throw new IllegalArgumentException("A prepared order must contain at least one product");
		}

		for (ProductCheckoutDetailsResponse product : products) {
			if (product.status() != ProductStatus.ACTIVE) {
				throw new ProductUnavailableException(product.productId(), product.status());
			}
		}
		Set<String> currencies = products.stream()
				.map(ProductCheckoutDetailsResponse::currency)
				.collect(Collectors.toSet());
		if (currencies.size() > 1) {
			throw new MixedCurrencyCartException(currencies);
		}

		String currencyCode = products.get(0).currency();
		Order order = new Order(preparation.cart().userId(), currencyCode);

		int lineNumber = 1;
		for (ProductCheckoutDetailsResponse product : products) {
			order.addItem(new OrderItem(
					lineNumber++,
					product.productId(),
					product.name(),
					product.unitPrice(),
					product.quantity()
			));
		}

		Order persistedOrder = orderRepository.saveAndFlush(order);
		OrderCreatedEvent event = OrderCreatedEvent.from(persistedOrder);
		outboxEventRepository.saveAndFlush(new OutboxEvent(
				OrderCreatedEvent.EVENT_TYPE,
				OrderCreatedEvent.AGGREGATE_TYPE,
				persistedOrder.getId(),
				event.toJson()
		));
		return persistedOrder;
	}
}
