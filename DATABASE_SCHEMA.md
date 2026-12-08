# Database Schema — My World

## 1. PostgreSQL Canonical Schema (Backend)

All migrations are managed via **Flyway** (`backend/src/main/resources/db/migration/`).

### Core Entities & Invariants
1. **`users`**
   - `id UUID PK`, `google_sub VARCHAR(128) UNIQUE NOT NULL`, `email VARCHAR(255) NOT NULL`, `display_name VARCHAR(80) NOT NULL`, `avatar_object_key VARCHAR(255)`, `account_status VARCHAR(24) NOT NULL` (`ACTIVE`, `DELETION_PENDING`, `DELETED`), `created_at TIMESTAMPTZ NOT NULL`, `deleted_at TIMESTAMPTZ`.
2. **`refresh_tokens`** *(updated in `V2__m1_auth_and_invite_hardening.sql`)*
   - `id UUID PK`, `user_id UUID FK -> users(id)`, `token_hash VARCHAR(64) UNIQUE NOT NULL`, `device_id VARCHAR(128) NOT NULL`, `token_family_id UUID NOT NULL`, `replaced_by_token_id UUID FK -> refresh_tokens(id)`, `expires_at TIMESTAMPTZ NOT NULL`, `revoked_at TIMESTAMPTZ`.
3. **`couple_spaces`**
   - `id UUID PK`, `status VARCHAR(24) NOT NULL` (`PENDING_PARTNER`, `ACTIVE`, `UNLINKED`), `relationship_start_at TIMESTAMPTZ`, `relationship_date_mode VARCHAR(16)` (`DATE_ONLY`, `EXACT_INSTANT`), `relationship_timezone VARCHAR(64)`, `shared_theme_id VARCHAR(48) NOT NULL`, `love_clock_theme_id VARCHAR(48) NOT NULL`, `next_message_seq BIGINT NOT NULL DEFAULT 0`, `version BIGINT NOT NULL DEFAULT 0`, `created_at TIMESTAMPTZ NOT NULL`, `unlinked_at TIMESTAMPTZ`.
4. **`couple_members`**
   - `couple_id UUID FK -> couple_spaces(id)`, `user_id UUID FK -> users(id)`, `role VARCHAR(24) NOT NULL` (`CREATOR`, `PARTNER`), `shared_nickname VARCHAR(60)`, `membership_status VARCHAR(24) NOT NULL` (`ACTIVE`, `LEFT`), `joined_at TIMESTAMPTZ NOT NULL`, `left_at TIMESTAMPTZ`, `PRIMARY KEY (couple_id, user_id)`.
   - **Invariant:** `CREATE UNIQUE INDEX uq_couple_member_active_user ON couple_members (user_id) WHERE membership_status = 'ACTIVE';` prevents a user from belonging to two active couples. Application + row-level lock on `couple_spaces` enforces `<= 2` active members per couple.
5. **`couple_invites`**
   - `id UUID PK`, `couple_id UUID FK`, `inviter_id UUID FK`, `token_hash VARCHAR(64) UNIQUE NOT NULL`, `expires_at TIMESTAMPTZ NOT NULL`, `used_by_user_id UUID`, `used_at TIMESTAMPTZ`, `revoked_at TIMESTAMPTZ`, `created_at TIMESTAMPTZ NOT NULL`.
6. **`couple_preferences`**
   - `couple_id UUID FK`, `pref_key VARCHAR(64)`, `pref_value TEXT NOT NULL`, `updated_by UUID FK`, `updated_at TIMESTAMPTZ NOT NULL`, `version BIGINT NOT NULL`, `PRIMARY KEY (couple_id, pref_key)`.
7. **`conversation_messages`**
   - `id UUID PK`, `couple_id UUID FK`, `sender_id UUID FK`, `client_message_id UUID NOT NULL`, `server_sequence BIGINT NOT NULL`, `message_type VARCHAR(24) NOT NULL` (`TEXT`, `IMAGE`, `VIDEO`, `VOICE`, `FILE`, `STICKER`, `GIF`, `SYSTEM`), `body TEXT`, `reply_to_message_id UUID`, `media_object_id UUID`, `metadata_json JSONB`, `created_at TIMESTAMPTZ NOT NULL`, `deleted_for_everyone_at TIMESTAMPTZ`, `deleted_by_user_id UUID`.
   - **Constraints:** `UNIQUE (couple_id, sender_id, client_message_id)` (idempotency); `UNIQUE (couple_id, server_sequence)` (deterministic cursor); `INDEX idx_messages_couple_seq ON conversation_messages (couple_id, server_sequence DESC)`.
8. **`message_receipts`**
   - `message_id UUID FK`, `recipient_id UUID FK`, `delivered_at TIMESTAMPTZ`, `read_at TIMESTAMPTZ`, `PRIMARY KEY (message_id, recipient_id)`.
   - `delete_for_everyone` rule: Allowed if `read_at IS NULL` (when unread) OR `NOW() <= read_at + INTERVAL '10 minutes'`. If recipient disabled read receipts, fallback uses `delivered_at + INTERVAL '10 minutes'`.
9. **`message_hidden_for_user`**
   - `message_id UUID FK`, `user_id UUID FK`, `hidden_at TIMESTAMPTZ NOT NULL`, `PRIMARY KEY (message_id, user_id)` (supports delete-for-self cleanly without mutating partner's view).
10. **`media_objects`**
    - `id UUID PK`, `couple_id UUID FK`, `owner_id UUID FK`, `object_key VARCHAR(512) UNIQUE NOT NULL`, `thumbnail_key VARCHAR(512)`, `mime_type VARCHAR(128) NOT NULL`, `size_bytes BIGINT NOT NULL CHECK (size_bytes > 0 AND size_bytes <= 209715200)`, `checksum_sha256 VARCHAR(64)`, `upload_status VARCHAR(24) NOT NULL`, `scan_status VARCHAR(24) NOT NULL`, `created_at TIMESTAMPTZ NOT NULL`, `deleted_at TIMESTAMPTZ`.
11. **`mood_statuses`**, **`calendar_events`** (extended in `V7` with `updated_by`, date indexes; enforces `all_day BOOLEAN`, `local_date DATE`, `start_at TIMESTAMPTZ`, `recurrence_rule`, `version`), **`virtual_dates`** (extended in `V7` with `updated_by`, `completed_at`, `checklist_json TEXT`, `version`), **`game_sessions`** (extended in `V8` with `player_one_id`, `player_two_id`, `move_count`, `ended_reason`, `finished_at`, `board_state_json TEXT`), **`game_moves`** (extended in `V8` with `move_payload_json TEXT` + unique `(session_id, player_id, move_idempotency_key)`), **`device_tokens`**, **`user_notification_preferences`**, **`shared_asset_favorites`**.

---

## 2. Android Room Local Schema (v6 — `MIGRATION_5_6`)

- `local_messages`: `clientMessageId` (PK), `serverMessageId` (unique nullable), `coupleId`, `senderId`, `serverSequence` (nullable), `messageType`, `body`, `localMediaUri`, `mediaObjectId`, `mimeType`, `fileName`, `sizeBytes`, `durationMs`, `uploadProgress`, `stickerId`, `replyToMessageId`, `replyPreviewBody`, `hiddenLocally`, `syncState`, `retryCount`, `nextRetryAtEpochMs`, `createdAtEpochMs`, `deliveredAtEpochMs`, `readAtEpochMs`, `deletedForEveryoneAtEpochMs`.
- `sync_cursors`: `(coupleId, streamName)` PK -> `lastSequence`, `updatedAtEpochMs`.
- `cached_couple_state`: `coupleId` PK, `payloadJson`, `updatedAtEpochMs` (offline-first Home & shared settings cache).
- `cached_moods`: `(coupleId, userId)` PK, `moodCode`, `optionalText`, `expiresAtIso`, `updatedAtIso`.
- `cached_calendar_events`: `id` PK, `coupleId`, `payloadJson`, `updatedAtEpochMs` (offline-first Love Calendar cache).
- `cached_virtual_dates`: `id` PK, `coupleId`, `payloadJson`, `scheduledAtEpochMs` (offline-first Virtual Dates & Date Log cache).
- `cached_game_sessions`: `id` PK, `coupleId`, `gameType`, `stateVersion`, `payloadJson`, `updatedAtEpochMs` (offline-first multiplayer game cache & reconnect recovery).
