# Project Status — My World

**Current Phase:** Milestone 2 Complete — Ready for Owner Review & Milestone 3 Approval  
**App Package:** `com.myworld.app`  
**Owner-Confirmed Scope:** Full Blueprint feature set in v1.0, delivered sequentially through M0 -> M9 vertical slices.

## Completed Features
- Architecture analysis and product requirement baseline from `Couple_Companion_Project_Blueprint.docx`.
- **Milestone 0 Complete:** Living docs, `infra/docker-compose.yml`, `backend/` & 15-module `android/` skeletons, `V1` Flyway schema, outbox & Love Clock spikes.
- **Milestone 1 Complete:** Google Sign-In, HS256 JWT + rotating refresh tokens (`V2`), atomic `CoupleSpace` linking, SHA-256 single-use invites, couple ABAC guard, profile edit, unlink, account deletion.
- **Milestone 2 Complete:**
  - Backend `couple` shared settings sync (`PATCH /api/v1/couples/{id}/settings` with optimistic `expectedVersion` conflict detection, Love Clock date/mode/timezone/themes, shared chat themes, shared member nicknames, `V3` migration) and `mood` module (`PUT/GET/DELETE /api/v1/couples/{id}/mood` with 9 presets & automatic expiry, `23/23` backend tests passing).
  - Android Room DB v2 migration (`CachedCoupleEntity`, `CachedMoodEntity`), offline-first `SessionRepository` & `MoodRepository`, 6 Love Clock themes + 5 Shared Chat themes (`CoupleThemePalettes`), `PartnerAvatar` with initials fallback, visibility-scoped 1s Love Clock ticker, Mood editor, and Chat theme/nickname sync controls (`8/8` Android unit tests + `:app:assembleDebug` passing).

## Pending Milestones
- **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone <=10 min after seen).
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
