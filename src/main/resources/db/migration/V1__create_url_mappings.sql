CREATE TABLE IF NOT EXISTS url_mappings (
    id BIGINT PRIMARY KEY,
    code VARCHAR(16) NOT NULL,
    long_url VARCHAR(2048) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NULL,
    CONSTRAINT uq_url_mappings_code UNIQUE (code)
);

CREATE INDEX IF NOT EXISTS idx_url_mappings_expires_at
    ON url_mappings (expires_at)
    WHERE expires_at IS NOT NULL;
