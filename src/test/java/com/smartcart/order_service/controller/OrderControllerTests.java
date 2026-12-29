package com.smartcart.order_service.controller;

import com.smartcart.order_service.dto.response.OrderItemResponse;
import com.smartcart.order_service.dto.response.OrderResponse;
import com.smartcart.order_service.enums.OrderStatus;
import com.smartcart.order_service.exception.ApiExceptionHandler;
import com.smartcart.order_service.exception.OrderNotFoundException;
import com.smartcart.order_service.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import(ApiExceptionHandler.class)
class OrderControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private OrderService orderService;

	@Test
	void returnsOrderAndItemsWhenFound() throws Exception {
		UUID orderId = UUID.randomUUID();
		UUID userId = UUID.randomUUID();
		UUID productId = UUID.randomUUID();
		UUID reservationId = UUID.randomUUID();
		OrderResponse response = new OrderResponse(
				orderId,
				userId,
				OrderStatus.CONFIRMED,
				"USD",
				new BigDecimal("49.9800"),
				reservationId,
				List.of(new OrderItemResponse(
						UUID.randomUUID(),
						productId,
						"Wireless speaker",
						new BigDecimal("24.9900"),
						2,
						new BigDecimal("49.9800")
				)),
				Instant.parse("2026-12-22T12:00:00Z"),
				Instant.parse("2026-12-22T12:05:00Z")
		);
		when(orderService.getOrderById(orderId)).thenReturn(response);

		mockMvc.perform(get("/api/v1/orders/{orderId}", orderId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(orderId.toString()))
				.andExpect(jsonPath("$.userId").value(userId.toString()))
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.currency").value("USD"))
				.andExpect(jsonPath("$.totalAmount").value(49.98))
				.andExpect(jsonPath("$.inventoryReservationId").value(reservationId.toString()))
				.andExpect(jsonPath("$.items[0].productId").value(productId.toString()))
				.andExpect(jsonPath("$.items[0].productName").value("Wireless speaker"))
				.andExpect(jsonPath("$.items[0].unitPrice").value(24.99))
				.andExpect(jsonPath("$.items[0].quantity").value(2))
				.andExpect(jsonPath("$.items[0].subtotal").value(49.98))
				.andExpect(jsonPath("$.createdAt").value("2026-12-22T12:00:00Z"))
				.andExpect(jsonPath("$.updatedAt").value("2026-12-22T12:05:00Z"));
	}

	@Test
	void returnsNotFoundWhenOrderDoesNotExist() throws Exception {
		UUID orderId = UUID.randomUUID();
		when(orderService.getOrderById(orderId)).thenThrow(new OrderNotFoundException(orderId));

		mockMvc.perform(get("/api/v1/orders/{orderId}", orderId))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.timestamp").exists())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.error").value("Not Found"))
				.andExpect(jsonPath("$.message").value("Order with id " + orderId + " was not found"))
				.andExpect(jsonPath("$.path").value("/api/v1/orders/" + orderId));
	}

	@Test
	void returnsBadRequestForInvalidUuid() throws Exception {
		mockMvc.perform(get("/api/v1/orders/not-a-uuid"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.timestamp").exists())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.error").value("Bad Request"))
				.andExpect(jsonPath("$.message").value("Invalid value for path parameter 'orderId'"))
				.andExpect(jsonPath("$.path").value("/api/v1/orders/not-a-uuid"));

		verifyNoInteractions(orderService);
	}
}
