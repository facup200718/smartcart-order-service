ALTER TABLE outbox_events
    ADD COLUMN claimed_at TIMESTAMPTZ,
    ADD COLUMN claim_token UUID;

CREATE INDEX idx_outbox_available_events
    ON outbox_events (created_at)
    WHERE published_at IS NULL;