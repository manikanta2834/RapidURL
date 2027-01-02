ALTER TABLE click_events
    ADD COLUMN IF NOT EXISTS source VARCHAR(16) NOT NULL DEFAULT 'direct',
    ADD COLUMN IF NOT EXISTS country VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_click_events_code_source_time
    ON click_events (short_code, source, clicked_at DESC);
