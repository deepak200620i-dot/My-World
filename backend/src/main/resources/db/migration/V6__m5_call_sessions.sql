-- My World — M5 Call Sessions

CREATE TABLE call_sessions (
    id UUID PRIMARY KEY,
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    caller_id UUID NOT NULL REFERENCES users(id),
    callee_id UUID NOT NULL REFERENCES users(id),
    call_type VARCHAR(16) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'RINGING',
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    answered_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,
    end_reason VARCHAR(48),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_call_sessions_couple_created
    ON call_sessions (couple_id, created_at DESC);
