CREATE TABLE IF NOT EXISTS url_webhooks (
    short_code VARCHAR(16) PRIMARY KEY,
    webhook_url VARCHAR(2048) NOT NULL,
    threshold_clicks BIGINT NOT NULL,
    triggered_at TIMESTAMPTZ NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
