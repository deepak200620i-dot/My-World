-- My World — M6 Love Calendar & Virtual Dates extensions

ALTER TABLE calendar_events
    ADD COLUMN updated_by UUID REFERENCES users(id);

CREATE INDEX idx_calendar_events_couple_local_date
    ON calendar_events (couple_id, local_date);

CREATE INDEX idx_calendar_events_couple_start_at
    ON calendar_events (couple_id, start_at);

ALTER TABLE virtual_dates
    ADD COLUMN updated_by UUID REFERENCES users(id),
    ADD COLUMN completed_at TIMESTAMPTZ,
    ADD COLUMN checklist_json TEXT,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE INDEX idx_virtual_dates_couple_scheduled
    ON virtual_dates (couple_id, scheduled_at DESC);
