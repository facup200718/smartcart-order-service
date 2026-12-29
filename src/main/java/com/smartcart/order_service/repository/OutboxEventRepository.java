package com.smartcart.order_service.repository;

import com.smartcart.order_service.entity.OutboxEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository
		extends JpaRepository<OutboxEvent, UUID> {

	List<OutboxEvent> findAllByPublishedAtIsNullOrderByCreatedAtAsc(
			Pageable pageable
	);

	@Query(value = """
            SELECT *
            FROM outbox_events
            WHERE published_at IS NULL
              AND (
                    claimed_at IS NULL
                    OR claimed_at < :leaseExpiration
              )
            ORDER BY created_at ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
	List<OutboxEvent> findEventsToClaim(
			@Param("leaseExpiration") Instant leaseExpiration,
			@Param("batchSize") int batchSize
	);

	@Modifying(
			flushAutomatically = true,
			clearAutomatically = true
	)
	@Query(value = """
            UPDATE outbox_events
            SET published_at = :publishedAt,
                claimed_at = NULL,
                claim_token = NULL
            WHERE id = :eventId
              AND claim_token = :claimToken
              AND published_at IS NULL
            """, nativeQuery = true)
	int markAsPublished(
			@Param("eventId") UUID eventId,
			@Param("claimToken") UUID claimToken,
			@Param("publishedAt") Instant publishedAt
	);

	@Modifying(
			flushAutomatically = true,
			clearAutomatically = true
	)
	@Query(value = """
            UPDATE outbox_events
            SET claimed_at = NULL,
                claim_token = NULL
            WHERE id = :eventId
              AND claim_token = :claimToken
              AND published_at IS NULL
            """, nativeQuery = true)
	int releaseClaim(
			@Param("eventId") UUID eventId,
			@Param("claimToken") UUID claimToken
	);
}