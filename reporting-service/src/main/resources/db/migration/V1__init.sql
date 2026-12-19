CREATE TABLE daily_merchant_stats (
    merchant_id VARCHAR(64) NOT NULL,
    day DATE NOT NULL,
    payments_count BIGINT NOT NULL DEFAULT 0,
    completed_amount_minor BIGINT NOT NULL DEFAULT 0,
    refunded_amount_minor BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (merchant_id, day)
);

CREATE TABLE consumer_offset (
    consumer VARCHAR(64) PRIMARY KEY,
    last_id  BIGINT NOT NULL
);

INSERT INTO consumer_offset (consumer, last_id)
VALUES ('payment-events', 0)
ON CONFLICT (consumer) DO NOTHING;

CREATE TABLE processed_events (
    event_id     UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
