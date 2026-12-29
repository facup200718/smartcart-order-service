package com.smartcart.order_service.service;

import com.smartcart.order_service.dto.response.OrderResponse;
import com.smartcart.order_service.exception.OrderNotFoundException;
import com.smartcart.order_service.mapper.OrderMapper;
import com.smartcart.order_service.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OrderService {

	private final OrderRepository orderRepository;
	private final OrderMapper orderMapper;

	public OrderService(OrderRepository orderRepository, OrderMapper orderMapper) {
		this.orderRepository = orderRepository;
		this.orderMapper = orderMapper;
	}

	@Transactional(readOnly = true)
	public OrderResponse getOrderById(UUID orderId) {
		return orderRepository.findById(orderId)
				.map(orderMapper::toResponse)
				.orElseThrow(() -> new OrderNotFoundException(orderId));
	}
}
