# Project Status — My World

**Current Phase:** Milestone 4 Complete — Ready for Owner Review & Milestone 5 Approval  
**App Package:** `com.myworld.app`  
**Owner-Confirmed Scope:** Full Blueprint feature set in v1.0, delivered sequentially through M0 -> M9 vertical slices.

## Completed Features
- Architecture analysis and product requirement baseline from `Couple_Companion_Project_Blueprint.docx`.
- **Milestone 0 Complete:** Living docs, `infra/docker-compose.yml`, `backend/` & 15-module `android/` skeletons, `V1` Flyway schema, outbox & Love Clock spikes.
- **Milestone 1 Complete:** Google Sign-In, HS256 JWT + rotating refresh tokens (`V2`), atomic `CoupleSpace` linking, SHA-256 single-use invites, couple ABAC guard, profile edit, unlink, account deletion.
- **Milestone 2 Complete:** Shared couple settings sync (`PATCH /settings` with optimistic `version`, `V3`), Love Clock + 6 themes, Mood Status + expiry, 5 Shared Chat themes, shared nicknames, Room v2 cache.
- **Milestone 3 Complete:** Durable text chat (`V4`, Room v3 outbox, idempotent sequence, receipts, cursor sync, foreground STOMP WS, FCM wake-up, 10-min delete-for-everyone, privacy toggles, diagnostics).
- **Milestone 4 Complete:**
  - Backend `media` (S3/MinIO single & 10 MB-chunk multipart presigner up to 200 MB, `MagicByteValidator`, short-lived signed download URLs, automatic S3 deletion on message delete-for-everyone, Flyway `V5`), `expressions` (16-sticker curated pack across 8 categories + favorites + gated GIF catalog), and typed media/sticker support in `MessageService` (`34/34` backend tests passing).
  - Android Room v4 (`MIGRATION_3_4`), EXIF-stripped `ImageCompressor`, `VoiceNoteRecorder`/`VoiceNotePlayer` (AAC `.m4a`), streaming 8 KB-buffer `StreamingMediaUploader` (0–100% progress, zero 200 MB heap buffering), signed-URL TTL cache, Chat attachment tray, contextual `RECORD_AUDIO` mic bar, inline photo/voice/video/file/sticker bubbles, and searchable Sticker & GIF picker (`9/9` Android unit tests + `:app:assembleDebug` passing).

## Pending Milestones
- **M5:** Voice & Video Calling (WebRTC, Signaling, TURN, Foreground Service + `CallStyle`, Handover).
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
