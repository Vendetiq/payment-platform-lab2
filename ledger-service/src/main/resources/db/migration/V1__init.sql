CREATE TABLE ledger_entries (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL,
    merchant_id VARCHAR(64) NOT NULL,
    account VARCHAR(32) NOT NULL,
    direction VARCHAR(16) NOT NULL,
    amount_minor BIGINT NOT NULL,
    currency CHAR(3) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_ledger_merchant_currency ON ledger_entries(merchant_id, currency);
CREATE INDEX idx_ledger_payment_id ON ledger_entries(payment_id);
