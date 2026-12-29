CREATE TABLE orders (
    id UUID NOT NULL,
    user_id UUID,
    status VARCHAR(32) NOT NULL,
    currency_code CHAR(3) NOT NULL,
    total_amount NUMERIC(19, 4) NOT NULL,
    inventory_reservation_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    status_changed_at TIMESTAMPTZ NOT NULL,
    confirmed_at TIMESTAMPTZ,
    CONSTRAINT pk_orders PRIMARY KEY (id),
    CONSTRAINT ck_orders_status CHECK (
        status IN (
            'PENDING',
            'RESERVING_INVENTORY',
            'VALIDATING_PRICE',
            'CONFIRMED',
            'REJECTED',
            'PRICE_CHANGED',
            'VALIDATION_FAILED'
        )
    ),
    CONSTRAINT ck_orders_currency_code CHECK (currency_code ~ '^[A-Z]{3}$'),
    CONSTRAINT uq_orders_inventory_reservation_id UNIQUE (inventory_reservation_id)
);

CREATE INDEX idx_orders_status_created_at
    ON orders (status, created_at);

CREATE INDEX idx_orders_user_created_at
    ON orders (user_id, created_at);

CREATE TABLE order_items (
    id UUID NOT NULL,
    order_id UUID NOT NULL,
    line_number INTEGER NOT NULL,
    product_id UUID NOT NULL,
    product_name_snapshot TEXT NOT NULL,
    unit_price_snapshot NUMERIC(19, 4) NOT NULL,
    quantity INTEGER NOT NULL,
    CONSTRAINT pk_order_items PRIMARY KEY (id),
    CONSTRAINT uq_order_items_order_line UNIQUE (order_id, line_number),
    CONSTRAINT fk_order_items_order FOREIGN KEY (order_id)
        REFERENCES orders (id)
        ON DELETE CASCADE
);
