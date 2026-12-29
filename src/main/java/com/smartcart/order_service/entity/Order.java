package com.smartcart.order_service.entity;

import com.smartcart.order_service.enums.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Currency;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
		name = "orders",
		indexes = {
				@Index(name = "idx_orders_status_created_at", columnList = "status, created_at"),
				@Index(name = "idx_orders_user_created_at", columnList = "user_id, created_at")
		},
		uniqueConstraints = @UniqueConstraint(
				name = "uq_orders_inventory_reservation_id",
				columnNames = "inventory_reservation_id"
		)
)
public class Order implements Persistable<UUID> {

	@Id
	@Column(nullable = false, updatable = false)
	private UUID id = UUID.randomUUID();

	@Column(name = "user_id")
	private UUID userId;

	@NotNull
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 32)
	private OrderStatus status = OrderStatus.PENDING;

	@NotBlank
	@Pattern(regexp = "[A-Z]{3}")
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "currency_code", nullable = false, length = 3, columnDefinition = "char(3)")
	private String currencyCode;

	@NotNull
	@Digits(integer = 15, fraction = 4)
	@Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
	private BigDecimal totalAmount = BigDecimal.ZERO.setScale(4);

	@Column(name = "inventory_reservation_id")
	private UUID inventoryReservationId;

	@NotNull
	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@NotNull
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@NotNull
	@Column(name = "status_changed_at", nullable = false)
	private Instant statusChangedAt;

	@Column(name = "confirmed_at")
	private Instant confirmedAt;

	@OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
	@JoinColumn(name = "order_id", nullable = false)
	@OrderBy("lineNumber ASC")
	private List<@Valid OrderItem> items = new ArrayList<>();

	@Transient
	private boolean newEntity = true;

	protected Order() {
	}

	public Order(UUID userId, String currencyCode) {
		this.userId = userId;
		this.currencyCode = validateCurrencyCode(currencyCode);
	}

	public UUID getId() {
		return id;
	}

	@Override
	public boolean isNew() {
		return newEntity;
	}

	public UUID getUserId() {
		return userId;
	}

	public OrderStatus getStatus() {
		return status;
	}

	public String getCurrencyCode() {
		return currencyCode;
	}

	public BigDecimal getTotalAmount() {
		return totalAmount;
	}

	public UUID getInventoryReservationId() {
		return inventoryReservationId;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public Instant getStatusChangedAt() {
		return statusChangedAt;
	}

	public Instant getConfirmedAt() {
		return confirmedAt;
	}

	public List<OrderItem> getItems() {
		return Collections.unmodifiableList(items);
	}

	public void setStatus(OrderStatus status) {
		OrderStatus newStatus = Objects.requireNonNull(status, "status");
		if (this.status != newStatus) {
			this.status = newStatus;
			this.statusChangedAt = Instant.now();
			if (newStatus == OrderStatus.CONFIRMED && confirmedAt == null) {
				confirmedAt = this.statusChangedAt;
			}
		}
	}

	public void setInventoryReservationId(UUID inventoryReservationId) {
		this.inventoryReservationId = inventoryReservationId;
	}

	public void addItem(OrderItem item) {
		OrderItem newItem = Objects.requireNonNull(item, "item");
		if (items.stream().anyMatch(existing -> existing.getLineNumber() == newItem.getLineNumber())) {
			throw new IllegalArgumentException("Order line numbers must be unique within an order");
		}
		items.add(newItem);
		recalculateTotal();
	}

	public boolean removeItem(OrderItem item) {
		boolean removed = items.remove(item);
		if (removed) {
			recalculateTotal();
		}
		return removed;
	}

	public void recalculateTotal() {
		BigDecimal intermediateTotal = BigDecimal.ZERO.setScale(4);
		for (OrderItem item : items) {
			intermediateTotal = intermediateTotal.add(item.getLineSubtotal());
		}

		int minorUnitDigits = Currency.getInstance(currencyCode).getDefaultFractionDigits();
		if (minorUnitDigits < 0) {
			throw new IllegalStateException("Currency does not define a supported minor unit: " + currencyCode);
		}
		totalAmount = intermediateTotal
				.setScale(minorUnitDigits, RoundingMode.HALF_UP)
				.setScale(4, RoundingMode.UNNECESSARY);
	}

	@PrePersist
	void beforeInsert() {
		Instant now = Instant.now();
		if (createdAt == null) {
			createdAt = now;
		}
		if (updatedAt == null) {
			updatedAt = now;
		}
		if (statusChangedAt == null) {
			statusChangedAt = createdAt;
		}
		recalculateTotal();
	}

	@PreUpdate
	void beforeUpdate() {
		updatedAt = Instant.now();
	}

	@PostPersist
	@PostLoad
	void markNotNew() {
		newEntity = false;
	}

	private static String validateCurrencyCode(String currencyCode) {
		String code = Objects.requireNonNull(currencyCode, "currencyCode");
		if (!code.matches("[A-Z]{3}")) {
			throw new IllegalArgumentException("Currency code must be a three-letter uppercase ISO code");
		}
		Currency.getInstance(code);
		return code;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) {
			return true;
		}
		if (!(other instanceof Order order)) {
			return false;
		}
		return id.equals(order.id);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id);
	}
}
