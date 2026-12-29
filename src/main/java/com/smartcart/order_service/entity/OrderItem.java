package com.smartcart.order_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
		name = "order_items",
		uniqueConstraints = @UniqueConstraint(
				name = "uq_order_items_order_line",
				columnNames = {"order_id", "line_number"}
		)
)
public class OrderItem {

	@Id
	@Column(nullable = false, updatable = false)
	private UUID id = UUID.randomUUID();

	@NotNull
	@Column(name = "product_id", nullable = false)
	private UUID productId;

	@NotBlank
	@Column(name = "product_name_snapshot", nullable = false, columnDefinition = "text")
	private String productNameSnapshot;

	@NotNull
	@Digits(integer = 15, fraction = 4)
	@Column(name = "unit_price_snapshot", nullable = false, precision = 19, scale = 4)
	private BigDecimal unitPriceSnapshot;

	@NotNull
	@Column(nullable = false)
	private Integer quantity;

	@Column(name = "line_number", nullable = false)
	private int lineNumber;

	protected OrderItem() {
	}

	public OrderItem(
			int lineNumber,
			UUID productId,
			String productNameSnapshot,
			BigDecimal unitPriceSnapshot,
			Integer quantity
	) {
		this.lineNumber = lineNumber;
		this.productId = productId;
		this.productNameSnapshot = productNameSnapshot;
		this.unitPriceSnapshot = unitPriceSnapshot == null
				? null
				: unitPriceSnapshot.setScale(4, RoundingMode.UNNECESSARY);
		this.quantity = quantity;
	}

	public UUID getId() {
		return id;
	}

	public UUID getProductId() {
		return productId;
	}

	public String getProductNameSnapshot() {
		return productNameSnapshot;
	}

	public BigDecimal getUnitPriceSnapshot() {
		return unitPriceSnapshot;
	}

	public Integer getQuantity() {
		return quantity;
	}

	public int getLineNumber() {
		return lineNumber;
	}

	public BigDecimal getLineSubtotal() {
		if (unitPriceSnapshot == null || quantity == null) {
			throw new IllegalStateException("A line subtotal requires a unit price and quantity");
		}
		return unitPriceSnapshot.multiply(BigDecimal.valueOf(quantity.longValue()))
				.setScale(4, RoundingMode.UNNECESSARY);
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) {
			return true;
		}
		if (!(other instanceof OrderItem orderItem)) {
			return false;
		}
		return id.equals(orderItem.id);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id);
	}
}
