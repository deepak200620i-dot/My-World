# Project Status — My World

**Current Phase:** Milestone 0 Complete — Ready for Owner Review & Milestone 1 Approval  
**App Package:** `com.myworld.app`  
**Owner-Confirmed Scope:** Full Blueprint feature set in v1.0, delivered sequentially through M0 -> M9 vertical slices.

## Completed Features
- Architecture analysis and product requirement baseline from `Couple_Companion_Project_Blueprint.docx`.
- **Milestone 0 Complete:**
  - `progress.md` and all 11 living docs initialized.
  - `infra/docker-compose.yml` (PostgreSQL 16 + MinIO) and `.env.example`.
  - `backend/` Spring Boot 3.4 + Kotlin + Java 21 modular monolith skeleton with Flyway `V1__init_core_schema.sql`, `SecurityConfig`, `SystemHealthController`, `DeleteForEveryonePolicy` (`7/7` tests passing).
  - `android/` 15-module Jetpack Compose project (`minSdk = 29`, `targetSdk = 36`) with `MyWorldTheme`, `MyWorldDatabase` + `OutboxReconciler`, `BoundedImageLoaderFactory`, `MyWorldNotificationChannels`, `LoveClockCalculator`, and 5-tab shell (`:app:assembleDebug` + `4/4` unit tests passing).

## Pending Milestones
- **M1:** Google Sign-In, Couple Space creation, single-use invite linking, unlinking, profile.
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
