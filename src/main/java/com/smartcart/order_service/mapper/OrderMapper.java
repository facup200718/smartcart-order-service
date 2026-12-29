package com.smartcart.order_service.mapper;

import com.smartcart.order_service.dto.response.OrderItemResponse;
import com.smartcart.order_service.dto.response.OrderResponse;
import com.smartcart.order_service.entity.Order;
import com.smartcart.order_service.entity.OrderItem;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OrderMapper {

	public OrderResponse toResponse(Order order) {
		List<OrderItemResponse> items = order.getItems().stream()
				.map(this::toResponse)
				.toList();

		return new OrderResponse(
				order.getId(),
				order.getUserId(),
				order.getStatus(),
				order.getCurrencyCode(),
				order.getTotalAmount(),
				order.getInventoryReservationId(),
				items,
				order.getCreatedAt(),
				order.getUpdatedAt()
		);
	}

	public OrderItemResponse toResponse(OrderItem item) {
		return new OrderItemResponse(
				item.getId(),
				item.getProductId(),
				item.getProductNameSnapshot(),
				item.getUnitPriceSnapshot(),
				item.getQuantity(),
				item.getLineSubtotal()
		);
	}
}
