# Project Status — My World

**Current Phase:** Milestone 3 Complete — Ready for Owner Review & Milestone 4 Approval  
**App Package:** `com.myworld.app`  
**Owner-Confirmed Scope:** Full Blueprint feature set in v1.0, delivered sequentially through M0 -> M9 vertical slices.

## Completed Features
- Architecture analysis and product requirement baseline from `Couple_Companion_Project_Blueprint.docx`.
- **Milestone 0 Complete:** Living docs, `infra/docker-compose.yml`, `backend/` & 15-module `android/` skeletons, `V1` Flyway schema, outbox & Love Clock spikes.
- **Milestone 1 Complete:** Google Sign-In, HS256 JWT + rotating refresh tokens (`V2`), atomic `CoupleSpace` linking, SHA-256 single-use invites, couple ABAC guard, profile edit, unlink, account deletion.
- **Milestone 2 Complete:** Shared couple settings sync (`PATCH /settings` with optimistic `version`, `V3`), Love Clock + 6 themes, Mood Status + expiry, 5 Shared Chat themes, shared nicknames, Room v2 cache.
- **Milestone 3 Complete:**
  - Backend `messaging`, `realtime` (STOMP `/ws` + couple-topic `SUBSCRIBE` authorization), `notifications` (FCM token lifecycle, category preferences, quiet hours, `LoggingPushGateway`), privacy toggles (`PATCH /users/me/privacy`), and Flyway `V4` (`28/28` backend tests passing).
  - Android Room v3 (`MIGRATION_2_3`), Paging 3 `ChatRepository` with offline `PENDING` outbox, `MessageOutboxWorker` & `SyncMessagesWorker` (`HiltWorkerFactory`), foreground-only `ChatWebSocketClient` with jittered backoff, `MyWorldFirebaseMessagingService`, `NotificationDiagnostics`, Paging 3 Chat timeline (status badges, reply, copy, delete for self / 10-min delete for everyone, typing banner), and Settings privacy/notification/diagnostic controls (`9/9` Android unit tests + `:app:assembleDebug` passing).

## Pending Milestones
- **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs).
- **M2:** Home screen, Love Clock (+ themes), partner avatars, Mood Status, shared chat themes & nicknames.
- **M3:** Durable text chat, Room outbox, idempotency, receipts, cursor sync, FCM wake-up, delete-for-everyone (<=10 min after seen).
- **M4:** 200 MB multipart private uploads (photos, videos, voice notes, allowlisted files), curated stickers & licensed GIFs.
- **M5:** WebRTC voice/video calls, TURN relay, foreground service & `CallStyle` notifications, handover recovery.
- **M6:** Love Calendar (all-day timezone safety, annual recurrence, reminders) & Virtual Dates.
- **M7:** Server-authoritative multiplayer games (Ludo, Chess, Snakes & Ladders, Checkers).
- **M8:** In-game voice continuity & optional PiP/floating camera view with graceful fallback.
- **M9:** Hardening, low-end device profiling, security review, Play Store `targetSdk 36` launch prep.

## Known Bugs / Technical Debt
- None yet (initial M0 scaffold).

## Outstanding Owner Questions
1. **Love Clock Semantics:** Date-only (`00:00` in creator's timezone stored as UTC) vs. exact date-and-time? *(Proposed reversible default: support both, date-only as default.)*
2. **Low-End Physical Test Device:** Specific Android 10+ (2–4 GB RAM) device model to record baseline benchmarks on.
3. **Cloud Hosting Region & Budget:** Needed before M5 (TURN bandwidth) and M9 (production deploy).
4. **Sticker/GIF External Provider:** Curated first-party pack first; external GIF provider terms to be selected before M4B.
