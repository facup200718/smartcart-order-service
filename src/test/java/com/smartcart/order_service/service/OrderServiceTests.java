package com.smartcart.order_service.service;

import com.smartcart.order_service.dto.response.OrderResponse;
import com.smartcart.order_service.entity.Order;
import com.smartcart.order_service.entity.OrderItem;
import com.smartcart.order_service.enums.OrderStatus;
import com.smartcart.order_service.exception.OrderNotFoundException;
import com.smartcart.order_service.mapper.OrderMapper;
import com.smartcart.order_service.repository.OrderRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderServiceTests {

	private final OrderRepository orderRepository = mock(OrderRepository.class);
	private final OrderService orderService = new OrderService(orderRepository, new OrderMapper());

	@Test
	void returnsMappedOrderWhenItExists() {
		UUID orderId = UUID.randomUUID();
		Order order = new Order(UUID.randomUUID(), "USD");
		order.addItem(new OrderItem(
				1,
				UUID.randomUUID(),
				"Wireless speaker",
				new BigDecimal("24.9900"),
				2
		));
		order.setStatus(OrderStatus.CONFIRMED);
		when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

		OrderResponse response = orderService.getOrderById(orderId);

		assertEquals(order.getId(), response.id());
		assertEquals(order.getUserId(), response.userId());
		assertEquals(OrderStatus.CONFIRMED, response.status());
		assertEquals(new BigDecimal("49.9800"), response.totalAmount());
		assertEquals(1, response.items().size());
		assertEquals("Wireless speaker", response.items().get(0).productName());
		assertEquals(new BigDecimal("49.9800"), response.items().get(0).subtotal());
		verify(orderRepository).findById(orderId);
	}

	@Test
	void throwsOrderNotFoundWhenIdDoesNotExist() {
		UUID orderId = UUID.randomUUID();
		when(orderRepository.findById(orderId)).thenReturn(Optional.empty());

		assertThrows(OrderNotFoundException.class, () -> orderService.getOrderById(orderId));
	}
}
