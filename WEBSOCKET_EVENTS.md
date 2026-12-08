# WebSocket Events Specification — My World

## Connection & Lifecycle Rules
- **Endpoint:** `wss://<host>/ws` (STOMP over WebSocket with JWT validated during `CONNECT` handshake).
- **Foreground-Only Policy:** Android opens the WebSocket strictly when the app is in the foreground (or during an active call foreground service). Background delivery relies on FCM + REST cursor sync.
- **Reconnection:** Exponential backoff (`1s, 2s, 4s, 8s, 16s, 30s` + random jitter). Every reconnect triggers `GET /api/v1/couples/{coupleId}/messages?afterSeq={lastSeq}` to close any gap.

## Server -> Client Subscriptions
Subscribed per authenticated couple membership: `/topic/couples.{coupleId}` and user-private queue `/user/queue/events`.

| Event Type | Payload Summary | Idempotency / Ordering |
| :--- | :--- | :--- |
| `MESSAGE_CREATED` | `{ messageId, clientMessageId, senderId, serverSequence, type, body, mediaObjectId, createdAt }` | Ordered by `serverSequence`; deduplicated by `clientMessageId` |
| `MESSAGE_RECEIPT` | `{ messageIds[], recipientId, deliveredAt, readAt }` | Monotonic state upgrade only (`SENT < DELIVERED < READ`) |
| `MESSAGE_DELETED_FOR_EVERYONE` | `{ messageId, serverSequence, deletedAt, deletedBy }` | Wipes message body/media in Room & replaces with tombstone |
| `TYPING_STATE` | `{ userId, isTyping, expiresAt }` | Ephemeral (never persisted); suppressed if privacy toggle off |
| `COUPLE_SETTINGS_UPDATED` | `{ coupleId, version, loveClockThemeId, chatThemeId, relationshipStartAt, nicknames }` | Ignored if `version <= localVersion` |
| `MOOD_UPDATED` | `{ userId, moodCode, text, expiresAt, updatedAt }` | Overwrites by `updatedAt` |
| `CALENDAR_CHANGED` | `{ action (CREATED/UPDATED/DELETED), event / eventId }` | Triggers calendar & WorkManager reminder refresh |
| `VIRTUAL_DATE_CHANGED` | `{ action (CREATED/UPDATED/ACTIVE/COMPLETED/CANCELLED/DELETED), virtualDate / dateId }` | Triggers virtual date list & active date session refresh |
| `CALL_SIGNAL` | `{ callId, fromUserId, signalType (RING/ACCEPT/REJECT/OFFER/ANSWER/ICE/END), payload }` | Scoped to active call session |
| `GAME_STATE_UPDATED` | `{ id, coupleId, gameType, status, stateVersion, currentTurnUserId, boardStateJson, winnerUserId, moveCount, recentMoves }` | Authoritative snapshot persisted to Room; client reconciles on reconnect |

## Client -> Server Destinations
- `/app/couples.{coupleId}.typing` — Typing indicator pulse (rate-limited).
- `/app/couples.{coupleId}.call.signal` — Call signaling relay.
- `/app/couples.{coupleId}.game.move` — Optional low-latency move submission (mirrored with REST endpoint; always validated server-side with `expectedStateVersion` + `moveIdempotencyKey`).
