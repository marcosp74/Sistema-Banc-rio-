-- Referência do esquema SQLite criado pelo app em ExpenseDatabase.kt.

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS notification_records (
    notification_id TEXT NOT NULL PRIMARY KEY,
    package_name TEXT NOT NULL,
    received_at_ms INTEGER NOT NULL CHECK (received_at_ms >= 0),
    original_title TEXT NOT NULL DEFAULT '',
    original_text TEXT NOT NULL DEFAULT '',
    transaction_type TEXT NOT NULL DEFAULT 'nao_identificado',
    transaction_status TEXT NOT NULL DEFAULT 'nao_identificado',
    amount_cents INTEGER CHECK (amount_cents IS NULL OR amount_cents >= 0),
    merchant TEXT,
    latitude REAL,
    longitude REAL,
    accuracy_meters REAL,
    CHECK (
        (latitude IS NULL AND longitude IS NULL AND accuracy_meters IS NULL)
        OR (
            latitude IS NOT NULL
            AND longitude IS NOT NULL
            AND accuracy_meters IS NOT NULL
            AND latitude BETWEEN -90 AND 90
            AND longitude BETWEEN -180 AND 180
            AND accuracy_meters BETWEEN 0 AND 10000
        )
    )
);

CREATE INDEX IF NOT EXISTS idx_notification_records_received_at
    ON notification_records (received_at_ms);

CREATE INDEX IF NOT EXISTS idx_notification_records_report
    ON notification_records (transaction_type, transaction_status, received_at_ms);

CREATE TABLE IF NOT EXISTS storage_metadata (
    key TEXT PRIMARY KEY NOT NULL,
    value TEXT NOT NULL
);
