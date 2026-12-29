package com.smartcart.order_service.event;

import com.smartcart.order_service.entity.Order;
import com.smartcart.order_service.entity.OrderItem;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.UUID;

public record OrderCreatedEvent(
		UUID orderId,
		List<Item> items
) {

	public static final String EVENT_TYPE = "order.created";
	public static final String AGGREGATE_TYPE = "Order";

	public OrderCreatedEvent {
		items = List.copyOf(items);
	}

	public static OrderCreatedEvent from(Order order) {
		return new OrderCreatedEvent(
				order.getId(),
				order.getItems().stream()
						.map(item -> new Item(item.getProductId(), item.getQuantity()))
						.toList()
		);
	}

	public JsonNode toJson() {
		ObjectNode payload = JsonNodeFactory.instance.objectNode();
		payload.put("orderId", orderId.toString());
		ArrayNode eventItems = payload.putArray("items");
		for (Item item : items) {
			ObjectNode eventItem = eventItems.addObject();
			eventItem.put("productId", item.productId().toString());
			eventItem.put("quantity", item.quantity());
		}
		return payload;
	}

	public record Item(UUID productId, int quantity) {
	}
}
