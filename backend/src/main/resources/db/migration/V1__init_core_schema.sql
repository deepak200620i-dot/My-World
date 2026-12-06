-- My World — PostgreSQL 16 Core Baseline Schema (M0)

CREATE TABLE users (
    id UUID PRIMARY KEY,
    google_sub VARCHAR(128) NOT NULL UNIQUE,
    email VARCHAR(255) NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    avatar_object_key VARCHAR(255),
    account_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    device_id VARCHAR(128) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE couple_spaces (
    id UUID PRIMARY KEY,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING_PARTNER',
    relationship_start_at TIMESTAMPTZ,
    relationship_date_mode VARCHAR(16) NOT NULL DEFAULT 'DATE_ONLY',
    relationship_timezone VARCHAR(64) NOT NULL DEFAULT 'UTC',
    shared_theme_id VARCHAR(48) NOT NULL DEFAULT 'pastel_rose',
    love_clock_theme_id VARCHAR(48) NOT NULL DEFAULT 'pastel_dream',
    next_message_seq BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    unlinked_at TIMESTAMPTZ
);

CREATE TABLE couple_members (
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(24) NOT NULL,
    shared_nickname VARCHAR(60),
    membership_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    left_at TIMESTAMPTZ,
    PRIMARY KEY (couple_id, user_id)
);

-- Enforce single active couple per user
CREATE UNIQUE INDEX uq_couple_member_active_user
    ON couple_members (user_id)
    WHERE membership_status = 'ACTIVE';

CREATE TABLE couple_invites (
    id UUID PRIMARY KEY,
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    inviter_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_by_user_id UUID REFERENCES users(id),
    used_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE couple_preferences (
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    pref_key VARCHAR(64) NOT NULL,
    pref_value TEXT NOT NULL,
    updated_by UUID NOT NULL REFERENCES users(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (couple_id, pref_key)
);

CREATE TABLE media_objects (
    id UUID PRIMARY KEY,
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    owner_id UUID NOT NULL REFERENCES users(id),
    object_key VARCHAR(512) NOT NULL UNIQUE,
    thumbnail_key VARCHAR(512),
    mime_type VARCHAR(128) NOT NULL,
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0 AND size_bytes <= 209715200),
    checksum_sha256 VARCHAR(64),
    upload_status VARCHAR(24) NOT NULL DEFAULT 'INITIATED',
    scan_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ
);

CREATE TABLE conversation_messages (
    id UUID PRIMARY KEY,
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES users(id),
    client_message_id UUID NOT NULL,
    server_sequence BIGINT NOT NULL,
    message_type VARCHAR(24) NOT NULL,
    body TEXT,
    reply_to_message_id UUID REFERENCES conversation_messages(id),
    media_object_id UUID REFERENCES media_objects(id),
    metadata_json JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_for_everyone_at TIMESTAMPTZ,
    deleted_by_user_id UUID REFERENCES users(id),
    CONSTRAINT uq_msg_idempotency UNIQUE (couple_id, sender_id, client_message_id),
    CONSTRAINT uq_msg_couple_seq UNIQUE (couple_id, server_sequence)
);

CREATE INDEX idx_messages_couple_seq_desc
    ON conversation_messages (couple_id, server_sequence DESC);

CREATE TABLE message_receipts (
    message_id UUID NOT NULL REFERENCES conversation_messages(id) ON DELETE CASCADE,
    recipient_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    delivered_at TIMESTAMPTZ,
    read_at TIMESTAMPTZ,
    PRIMARY KEY (message_id, recipient_id)
);

CREATE TABLE message_hidden_for_user (
    message_id UUID NOT NULL REFERENCES conversation_messages(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    hidden_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (message_id, user_id)
);

CREATE TABLE mood_statuses (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    mood_code VARCHAR(32) NOT NULL,
    optional_text VARCHAR(160),
    expires_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_mood_user_couple UNIQUE (couple_id, user_id)
);

CREATE TABLE calendar_events (
    id UUID PRIMARY KEY,
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    creator_id UUID NOT NULL REFERENCES users(id),
    title VARCHAR(120) NOT NULL,
    description TEXT,
    all_day BOOLEAN NOT NULL DEFAULT FALSE,
    local_date DATE,
    start_at TIMESTAMPTZ,
    end_at TIMESTAMPTZ,
    recurrence_rule VARCHAR(64),
    reminder_minutes_before INT,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE virtual_dates (
    id UUID PRIMARY KEY,
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    creator_id UUID NOT NULL REFERENCES users(id),
    title VARCHAR(120) NOT NULL,
    scheduled_at TIMESTAMPTZ NOT NULL,
    activity_type VARCHAR(32) NOT NULL,
    description TEXT,
    status VARCHAR(24) NOT NULL DEFAULT 'PLANNED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE game_sessions (
    id UUID PRIMARY KEY,
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    game_type VARCHAR(32) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    state_version BIGINT NOT NULL DEFAULT 0,
    current_turn_user_id UUID REFERENCES users(id),
    board_state_json JSONB NOT NULL,
    winner_user_id UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE game_moves (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES game_sessions(id) ON DELETE CASCADE,
    sequence BIGINT NOT NULL,
    player_id UUID NOT NULL REFERENCES users(id),
    move_idempotency_key UUID NOT NULL,
    move_payload_json JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_game_move_seq UNIQUE (session_id, sequence),
    CONSTRAINT uq_game_move_idem UNIQUE (session_id, player_id, move_idempotency_key)
);

CREATE TABLE device_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    fcm_token VARCHAR(512) NOT NULL UNIQUE,
    platform VARCHAR(16) NOT NULL DEFAULT 'ANDROID',
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    revoked_at TIMESTAMPTZ
);

CREATE TABLE user_notification_preferences (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category VARCHAR(32) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    preview_mode VARCHAR(24) NOT NULL DEFAULT 'GENERIC',
    quiet_hours_start TIME,
    quiet_hours_end TIME,
    PRIMARY KEY (user_id, category)
);

CREATE TABLE shared_asset_favorites (
    couple_id UUID NOT NULL REFERENCES couple_spaces(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    asset_id VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (couple_id, user_id, asset_id)
);
