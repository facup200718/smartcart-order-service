package com.smartcart.order_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
		name = "outbox_events",
		indexes = @Index(
				name = "idx_outbox_published_at_created_at",
				columnList = "published_at, created_at"
		)
)
public class OutboxEvent {

	@Id
	@Column(nullable = false, updatable = false)
	private UUID id = UUID.randomUUID();

	@NotBlank
	@Column(name = "event_type", nullable = false, length = 100)
	private String eventType;

	@NotBlank
	@Column(name = "aggregate_type", nullable = false, length = 100)
	private String aggregateType;

	@NotNull
	@Column(name = "aggregate_id", nullable = false)
	private UUID aggregateId;

	@NotNull
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private JsonNode payload;

	@NotNull
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "published_at")
	private Instant publishedAt;

	@Column(name = "claimed_at")
	private Instant claimedAt;

	@Column(name = "claim_token")
	private UUID claimToken;

	protected OutboxEvent() {
	}

	public OutboxEvent(
			String eventType,
			String aggregateType,
			UUID aggregateId,
			JsonNode payload
	) {
		this.eventType = Objects.requireNonNull(eventType, "eventType");
		this.aggregateType = Objects.requireNonNull(aggregateType, "aggregateType");
		this.aggregateId = Objects.requireNonNull(aggregateId, "aggregateId");
		this.payload = Objects.requireNonNull(payload, "payload").deepCopy();
		this.createdAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public String getEventType() {
		return eventType;
	}

	public String getAggregateType() {
		return aggregateType;
	}

	public UUID getAggregateId() {
		return aggregateId;
	}

	public JsonNode getPayload() {
		return payload.deepCopy();
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getPublishedAt() {
		return publishedAt;
	}

	public void markPublished(Instant publishedAt) {
		this.publishedAt = Objects.requireNonNull(publishedAt, "publishedAt");
	}

	@PrePersist
	void setCreatedAtIfMissing() {
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}

	public Instant getClaimedAt() {
		return claimedAt;
	}

	public UUID getClaimToken() {
		return claimToken;
	}

	public void claim(UUID token, Instant claimedAt) {
		this.claimToken = Objects.requireNonNull(token, "token");
		this.claimedAt = Objects.requireNonNull(claimedAt, "claimedAt");
	}

	public void releaseClaim() {
		this.claimToken = null;
		this.claimedAt = null;
	}

	public void markPublished(Instant publishedAt, UUID token) {
		if (!Objects.equals(this.claimToken, token)) {
			throw new IllegalStateException(
					"Cannot publish an event claimed by another dispatcher"
			);
		}

		this.publishedAt = Objects.requireNonNull(publishedAt, "publishedAt");
		releaseClaim();
	}
}
