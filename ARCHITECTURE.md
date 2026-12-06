# Architecture — My World

## 1. High-Level System Architecture

```text
+-----------------------------------+       HTTPS / TLS (REST + Presigned S3)        +-----------------------------------+
|      Android Client (Kotlin)      | <----------------------------------------------> |   Spring Boot Modular Monolith    |
|  Jetpack Compose | Room | Hilt    |                                                  |   Java 21 + Kotlin + Flyway       |
|  WorkManager | Paging 3 | WebRTC  | <==== WebSocket / STOMP (Foreground Only) ====>  |                                   |
+-----------------------------------+                                                  +-----------------+-----------------+
          ^                                                                                              |
          | FCM Wake-up / Alert (Best-Effort)                                              +-------------+-------------+
          |                                                                                |                           |
+---------+-------------------------+                                                      v                           v
|  Firebase Cloud Messaging (FCM)   |                                         +--------------------+     +-----------------------+
+-----------------------------------+                                         |   PostgreSQL 16    |     | Private S3 Storage    |
                                                                              | Durable State/Seq  |     | (MinIO Local / S3)    |
                                                                              +--------------------+     +-----------------------+
```

## 2. Android Multi-Module Architecture
- **`:app`**: Entry point, Hilt root, Navigation host, Foreground Lifecycle observer, Baseline Profiles.
- **`:core:common`**: `DispatcherProvider`, `TimeProvider`, `AppResult`, PII-redacted `SafeLogger`.
- **`:core:model`**: Pure Kotlin domain types (`CoupleSpace`, `ChatMessage`, `MessageSyncState`, `LoveClockTheme`, `MoodStatus`, `OutboxEntry`).
- **`:core:designsystem`**: Warm/romantic Material 3 themes, shared couple theme tokens, standard Loading/Empty/Error/Offline composables.
- **`:core:network`**: Ktor/OkHttp REST client, STOMP WebSocket client, JWT refresh interceptor, `Idempotency-Key` support.
- **`:core:database`**: Room database (`MyWorldDatabase`), outbox & sync cursor tables, DAOs, migrations.
- **`:core:media`**: Multipart upload coordinator, client image compression/downsampling, Coil bounded cache, audio recording/playback.
- **`:core:notifications`**: FCM receiver, notification channels, WorkManager reconciliation workers, quiet-hours masking, diagnostics.
- **`:feature:auth-linking`**, **`:feature:home`**, **`:feature:chat`**, **`:feature:calling`**, **`:feature:games`**, **`:feature:together`**, **`:feature:settings`**: Feature modules depend only on `:core:*`, never on sibling `:feature:*` modules.

## 3. Backend Modular Monolith Structure
Packages under `com.myworld`:
- `config` — Security, CORS, WebSocket/STOMP, Jackson, Object Storage client, Rate Limiting.
- `shared` — Canonical error envelope (`ApiError`), `CoupleAuthorizationService`, `Idempotency` utilities, clock abstraction.
- `identity` — Google ID token verification, JWT + refresh token rotation, user profile, account deletion.
- `couple` — CoupleSpace lifecycle, SHA-256 hashed single-use invites, 2-member invariant, shared settings & nicknames.
- `messaging` — Durable messages, per-couple monotonic `server_sequence`, delivery/read receipts, 10-min-after-seen delete-for-everyone, cursor sync.
- `realtime` — Foreground WebSocket session registry and event fan-out.
- `media` — Multipart presigned upload intents, magic-byte/MIME validation (up to 200 MB), short-lived download URLs.
- `notifications` — FCM device token registry and dispatch policy.
- `calling` — Call state machine, signaling relay, ephemeral TURN credentials.
- `calendar` — Shared Love Calendar (all-day TZ-safe + timed events) and Virtual Dates.
- `mood` — Partner mood updates and expiry.
- `games` — Pure server-authoritative engines (Chess, Checkers, Ludo, Snakes & Ladders) + session/move persistence.

## 4. Guaranteed vs. Best-Effort Delivery Boundaries
- **Guaranteed (within server/client control):** Server writes to PostgreSQL before acknowledging; client writes to Room `PENDING` outbox before sending; monotonic `server_sequence` + `UNIQUE(couple_id, sender_id, client_message_id)` prevents duplicates; reconnect/app resume always pulls `after_seq` so no message is silently lost.
- **Best-Effort (OS/Network governed):** Immediate background delivery via FCM when device is in Doze, offline, OEM-restricted, or force-stopped. Push is strictly a wake-up signal, never proof of delivery.
