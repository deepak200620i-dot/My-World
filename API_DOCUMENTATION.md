# API Documentation — My World (`/api/v1`)

All endpoints require `Authorization: Bearer <access_jwt>` unless marked `[Public]`, enforce `CoupleAuthorizationService` for couple-scoped paths, and return structured errors:
```json
{
  "code": "ERROR_CODE",
  "message": "Human-readable safe summary",
  "traceId": "req-uuid",
  "timestamp": "2026-12-06T16:30:00Z"
}
```

## 1. System & Health
- `GET /api/v1/system/health` `[Public]` — Liveness & service status (`200 OK`).

## 2. Authentication & Identity (M1 — Implemented)
- `POST /api/v1/auth/google` `[Public]` — Exchanges verified Google ID token for `{ accessToken, refreshToken, expiresInSeconds, user }`. Rate-limited.
- `POST /api/v1/auth/refresh` `[Public]` — Rotates refresh token; revokes token family on reuse detection. Rate-limited.
- `POST /api/v1/auth/logout` — Revokes current device refresh token.
- `GET /api/v1/users/me` — Returns current user's profile and privacy settings.
- `PATCH /api/v1/users/me` — Updates display name.
- `PATCH /api/v1/users/me/privacy` *(M3 — Implemented)* — Updates `readReceiptsEnabled` and `typingIndicatorsEnabled`.
- `DELETE /api/v1/users/me` — Unlinks any active couple, revokes all refresh tokens, and scrubs/marks account deleted.

## 3. Couple Space & Invites (M1 Implemented / M2 Settings Pending)
- `POST /api/v1/couples` — Creates a new `CoupleSpace` (`CREATOR`). Fails `409` if user already has an active couple.
- `GET /api/v1/couples/current` — Returns the caller's active/pending couple space (`404` if none).
- `POST /api/v1/couples/{coupleId}/invites` — Generates single-use random `MW-XXXX-XXXX` invite code (SHA-256 hashed in DB, 24h expiry). Rate-limited.
- `DELETE /api/v1/couples/{coupleId}/invites/{inviteId}` — Revokes an unused invite.
- `POST /api/v1/couples/join` — Redeems invite code (`PARTNER`), atomically linking the 2nd user. Rate-limited.
- `POST /api/v1/couples/{coupleId}/unlink` — Unlinks couple space with `{"confirm": true}`.
- `GET /api/v1/couples/{coupleId}` — Returns couple state, partner info, shared nicknames, themes, Love Clock timestamp.
- `PATCH /api/v1/couples/{coupleId}/settings` *(M2 — Implemented)* — Updates shared Love Clock date/mode/timezone/theme, shared chat theme, or shared member nicknames with `expectedVersion` optimistic concurrency (`409 VERSION_CONFLICT` on stale version).

## 4. Messaging & Reconciliation (M3 — Implemented)
- `POST /api/v1/couples/{coupleId}/messages` — Idempotent send (`clientMessageId` UUID). Persists to PostgreSQL with monotonic `serverSequence`, triggers STOMP WS fan-out + FCM wake-up. Rate-limited.
- `GET /api/v1/couples/{coupleId}/messages?afterSeq={seq}&limit={n}` — Forward cursor reconciliation (reconnect/FCM wake).
- `GET /api/v1/couples/{coupleId}/messages?beforeSeq={seq}&limit={n}` — Reverse history pagination.
- `POST /api/v1/couples/{coupleId}/messages/ack-delivered` — Batch marks messages delivered (`recipientId != senderId`).
- `POST /api/v1/couples/{coupleId}/messages/ack-read` — Batch marks messages read (records `deliveredAt` only when `readReceiptsEnabled=false`).
- `DELETE /api/v1/couples/{coupleId}/messages/{messageId}?scope=SELF|EVERYONE` — Enforces `<= 10 minutes after seen` rule for `EVERYONE` (`deliveredAt + 10m` fallback when read receipts disabled).
- `PUT/DELETE /api/v1/devices/fcm-token` & `GET/PUT /api/v1/notifications/preferences` — Device FCM registration and category preferences.

## 5. Media & Expressions (M4 — Implemented, Max 200 MB, Multipart)
- `POST /api/v1/couples/{coupleId}/media/upload-intent` — Validates allowlisted MIME + size (`<= 209,715,200` bytes); returns single presigned PUT (`<= 10 MB`) or S3 multipart part URLs (`> 10 MB`). Rate-limited.
- `POST /api/v1/couples/{coupleId}/media/{mediaId}/complete` — Finalizes multipart upload, verifies actual object size & magic bytes (`MagicByteValidator`), marks `READY` (or deletes & rejects on spoofed content).
- `GET /api/v1/couples/{coupleId}/media/{mediaId}/download-url` — Returns short-lived (10 min) presigned GET URL.
- `GET /api/v1/couples/{coupleId}/expressions/catalog?category=&query=` — Returns curated sticker catalog and licensed GIF search results (when `GIPHY_API_KEY` is configured).
- `GET/PUT/DELETE /api/v1/couples/{coupleId}/expressions/favorites/{assetId}` — Manages couple-scoped sticker/GIF favorites.

## 6. Mood Status (M2 — Implemented) & Calendar / Dates / Calling / Games (M5–M8)
- `GET /api/v1/couples/{coupleId}/mood` — Returns non-expired partner & user mood statuses.
- `PUT /api/v1/couples/{coupleId}/mood` — Upserts caller's mood (`HAPPY`, `MISSING_YOU`, `TIRED`, `STRESSED`, `EXCITED`, `CALM`, `SAD`, `PLAYFUL`, `BUSY`) with optional text (max 160 chars) and expiry (`HOURS_4`, `HOURS_8`, `END_OF_DAY`, `NEVER`).
- `DELETE /api/v1/couples/{coupleId}/mood` — Clears caller's active mood.
- `GET/POST/PATCH/DELETE /api/v1/couples/{coupleId}/calendar-events` *(M6 — Implemented)* — Timezone-safe all-day (`localDate`) and timed (`startAt`) milestones, `ANNUAL`/`MONTHLY`/`NONE` recurrence projection, reminder settings, and `expectedVersion` optimistic concurrency (`409 VERSION_CONFLICT`).
- `GET/POST/PATCH/DELETE /api/v1/couples/{coupleId}/virtual-dates` *(M6 — Implemented)* — Planned intentional shared dates (`CONVERSATION_PROMPTS`, `QUESTION_GAME`, `SHARED_QUIZ`, `DRAWING_TOGETHER`, `DATE_CHECKLIST`, `PLANNED_CALL`), interactive checklists, and date history log.
- `POST /api/v1/couples/{coupleId}/virtual-dates/{dateId}/start` | `complete` | `cancel` *(M6 — Implemented)* — Transitions virtual date state (`PLANNED -> ACTIVE -> COMPLETED` / `CANCELLED`).
- `GET /api/v1/virtual-dates/activity-bank` *(M6 — Implemented)* — Returns curated non-copyrighted prompts, questions, and quiz decks.
- `POST /api/v1/couples/{coupleId}/calls` *(M5 — Implemented)* — Creates call session (`RINGING`), broadcasts `RING`, dispatches high-priority `CALL_RING` FCM, and returns ephemeral HMAC TURN credentials. Rate-limited.
- `GET /api/v1/couples/{coupleId}/calls/active` — Returns active/ringing call session + ICE servers (`204` if none).
- `POST /api/v1/couples/{coupleId}/calls/{callId}/answer` | `reject` | `end` — Call state transitions (`RINGING -> ACTIVE / REJECTED / MISSED / ENDED`).
- `POST /api/v1/couples/{coupleId}/calls/{callId}/signal` — Relays `OFFER`, `ANSWER`, `ICE`, `MEDIA_STATE` (fallback when STOMP WS is reconnecting).
- `GET/POST /api/v1/couples/{coupleId}/games` *(M7 — Implemented)* — Lists or starts a server-authoritative game session (`LUDO`, `CHESS`, `SNAKES_AND_LADDERS`, `CHECKERS`).
- `GET /api/v1/couples/{coupleId}/games/{sessionId}` *(M7 — Implemented)* — Returns authoritative board snapshot & recent move history (used on reconnect/process-death recovery).
- `POST /api/v1/couples/{coupleId}/games/{sessionId}/moves` *(M7 — Implemented)* — Validates turn ownership, `expectedStateVersion` (`409 VERSION_CONFLICT`), `moveIdempotencyKey` deduplication, and full rule legality before persisting & broadcasting `GAME_STATE_UPDATED`.
- `POST /api/v1/couples/{coupleId}/games/{sessionId}/forfeit` *(M7 — Implemented)* — Forfeits active match and awards win to partner.
- `PUT /api/v1/devices/fcm-token` | `PUT /api/v1/notifications/preferences`
