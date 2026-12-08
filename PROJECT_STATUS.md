# Project Status — My World

**Current Phase:** Milestone 8 Complete — Ready for Owner Review & Milestone 9 Approval  
**App Package:** `com.myworld.app`  
**Owner-Confirmed Scope:** Full Blueprint feature set in v1.0, delivered sequentially through M0 -> M9 vertical slices.

## Completed Features
- Architecture analysis and product requirement baseline from `Couple_Companion_Project_Blueprint.docx`.
- **Milestone 0 Complete:** Living docs, `infra/docker-compose.yml`, `backend/` & 15-module `android/` skeletons, `V1` Flyway schema, outbox & Love Clock spikes.
- **Milestone 1 Complete:** Google Sign-In, HS256 JWT + rotating refresh tokens (`V2`), atomic `CoupleSpace` linking, SHA-256 single-use invites, couple ABAC guard, profile edit, unlink, account deletion.
- **Milestone 2 Complete:** Shared couple settings sync (`PATCH /settings` with optimistic `version`, `V3`), Love Clock + 6 themes, Mood Status + expiry, 5 Shared Chat themes, shared nicknames, Room v2 cache.
- **Milestone 3 Complete:** Durable text chat (`V4`, Room v3 outbox, idempotent sequence, receipts, cursor sync, foreground STOMP WS, FCM wake-up, 10-min delete-for-everyone, privacy toggles, diagnostics).
- **Milestone 4 Complete:** 200 MB S3 multipart uploads (`V5`), magic-byte MIME validation, EXIF-stripped photo compression, voice notes (AAC `.m4a`), curated stickers & favorites, Room v4.
- **Milestone 5 Complete:** WebRTC calling (`V6`, TURN credentials, STOMP signaling, high-priority `CALL_RING` FCM, `:feature:calling` Foreground Service + `CallStyle`, ICE restart handover).
- **Milestone 6 Complete:**
  - Backend `calendar/` (`CalendarService`, `VirtualDateService`, `CalendarAndDatesController`, `NotificationService.notifyCalendarUpdate`, Flyway `V7`, `42/42` backend unit tests passing).
  - Android Love Calendar & Virtual Dates (`:core:model`, Room v5 `MIGRATION_4_5`, `:core:network` `TogetherRepository`, `:core:notifications` `WorkManagerCalendarReminderScheduler` respecting `CALENDAR` category & quiet hours, `:feature:home` `UpcomingTogetherCard`, `:feature:together` interactive activities/sketchpad/checklists/date log & explicit user-confirmed call triggers; `:app:assembleDebug` + `11/11` Android unit tests passing).
- **Milestone 7 Complete:**
  - Backend `games/` (`ChessEngine`, `CheckersEngine`, `SnakesLaddersEngine`, `LudoEngine`, `GameService`, `GameController`, `GameWebSocketController`, `NotificationService.notifyGameTurn`, Flyway `V8`, `47/47` backend unit tests passing).
  - Android `:core:model` (`GameType`, `GameSession`, `GameBoardSnapshot`), Room v6 (`MIGRATION_5_6` `cached_game_sessions`), `:core:network` `GameRepository` & WS `GameStateUpdated`, `:core:notifications` `GAME_TURN` routing, `:feature:games` Lobby + Ludo, Chess, Snakes & Ladders, and Checkers boards with reconnect sync & forfeit confirmation (`14/14` Android unit tests passing + `:app:assembleDebug`).
- **Milestone 8 Complete:**
  - In-Game Continuous Voice & Video (`CallDisplayMode`, `CallPipPolicy`, `WebRtcCallController` display-mode/sink swap & low-memory/camera audio-only fallback, draggable `InAppFloatingCallBubble`, `SystemPipCallContent`, `InGameCommunicationBar` in `:feature:games`, `AndroidManifest.xml` PiP configuration + `MainActivity` PiP & `onTrimMemory` lifecycle; `16/16` Android unit tests passing + `:app:assembleDebug` built at `115,700,809` bytes).

## Pending Milestones
- **M9:** Hardening, low-end device profiling, security review, Play Store `targetSdk 36` launch prep.

## Known Bugs / Technical Debt
- None yet (initial M0 scaffold).

## Outstanding Owner Questions
1. **Love Clock Semantics:** Date-only (`00:00` in creator's timezone stored as UTC) vs. exact date-and-time? *(Proposed reversible default: support both, date-only as default.)*
2. **Low-End Physical Test Device:** Specific Android 10+ (2–4 GB RAM) device model to record baseline benchmarks on.
3. **Cloud Hosting Region & Budget:** Needed before M5 (TURN bandwidth) and M9 (production deploy).
4. **Sticker/GIF External Provider:** Curated first-party pack first; external GIF provider terms to be selected before M4B.
