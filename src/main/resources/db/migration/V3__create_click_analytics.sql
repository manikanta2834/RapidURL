CREATE TABLE IF NOT EXISTS click_events (
    event_id UUID PRIMARY KEY,
    short_code VARCHAR(16) NOT NULL,
    clicked_at TIMESTAMPTZ NOT NULL,
    ip_hash VARCHAR(64) NOT NULL,
    user_agent VARCHAR(512),
    referrer VARCHAR(2048)
);

CREATE INDEX IF NOT EXISTS idx_click_events_code_time
    ON click_events (short_code, clicked_at DESC);

CREATE TABLE IF NOT EXISTS daily_click_stats (
    short_code VARCHAR(16) NOT NULL,
    click_date DATE NOT NULL,
    click_count BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (short_code, click_date)
);

CREATE TABLE IF NOT EXISTS dead_letter_events (
    event_id UUID PRIMARY KEY,
    stream_record_id VARCHAR(64) NOT NULL,
    payload TEXT NOT NULL,
    error_message TEXT NOT NULL,
    failed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
