# Project Status — My World

**Current Phase:** Milestone 5 Complete — Ready for Owner Review & Milestone 6 Approval  
**App Package:** `com.myworld.app`  
**Owner-Confirmed Scope:** Full Blueprint feature set in v1.0, delivered sequentially through M0 -> M9 vertical slices.

## Completed Features
- Architecture analysis and product requirement baseline from `Couple_Companion_Project_Blueprint.docx`.
- **Milestone 0 Complete:** Living docs, `infra/docker-compose.yml`, `backend/` & 15-module `android/` skeletons, `V1` Flyway schema, outbox & Love Clock spikes.
- **Milestone 1 Complete:** Google Sign-In, HS256 JWT + rotating refresh tokens (`V2`), atomic `CoupleSpace` linking, SHA-256 single-use invites, couple ABAC guard, profile edit, unlink, account deletion.
- **Milestone 2 Complete:** Shared couple settings sync (`PATCH /settings` with optimistic `version`, `V3`), Love Clock + 6 themes, Mood Status + expiry, 5 Shared Chat themes, shared nicknames, Room v2 cache.
- **Milestone 3 Complete:** Durable text chat (`V4`, Room v3 outbox, idempotent sequence, receipts, cursor sync, foreground STOMP WS, FCM wake-up, 10-min delete-for-everyone, privacy toggles, diagnostics).
- **Milestone 4 Complete:** 200 MB S3 multipart uploads (`V5`), magic-byte MIME validation, EXIF-stripped photo compression, voice notes (AAC `.m4a`), curated stickers & favorites, Room v4.
- **Milestone 5 Complete:**
  - Backend `calling` (`CallService`, `CallController`, STOMP `/app/couples.{coupleId}.call.signal`, `TurnCredentialService` minting ephemeral HMAC-SHA1 TURN credentials, high-priority `CALL_RING` FCM wake-up, Flyway `V6`, `37/37` backend tests passing).
  - Android `:feature:calling` (`WebRtcCallController` using `io.github.webrtc-sdk:android:150.7871.09` with lazy factory init, audio-only fallback, and `ConnectivityManager` network-handover ICE restart; `CallAudioController` for speaker/Bluetooth & cellular-call audio focus pauses; `ActiveCallForegroundService` + `NotificationCompat.CallStyle` incoming/ongoing actions; `ActiveCallOverlay` and Chat Call/Video triggers, `:app:assembleDebug` + `9/9` unit tests passing).

## Pending Milestones
- **M6:** Love Calendar & Virtual Dates (Recurring Milestones, All-Day TZ Safety, Reminders, Virtual Date Planner/Activities).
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
