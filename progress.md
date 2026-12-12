# My World — Engineering Progress Tracker

**Working Repo:** `c:\Users\sonli gupta\Desktop\My World`  
**Canonical Specification:** `Couple_Companion_Project_Blueprint.docx`  
**Last Updated:** 2026-12-12

---

## Post-M9 Two-Device QA Fix Pass (COMPLETE)

- Resolved incoming call `CallStyle` crash loop (`USE_FULL_SCREEN_INTENT`, `setFullScreenIntent`, `setOngoing(true)`, `CallNotificationHelper` fallback, callee permission prompt before `acceptIncomingCall`, Activity-based Answer action, `"open_tab"` routing, `collect` instead of `collectLatest`).
- Added `CallRingtoneController`, `InAppSoundEffectPlayer`, audio-enabled `*_v2` notification channels, WebSocket chime/alert triggers in `SessionViewModel`, and `Test Sound & Alert` button in Settings.
- Modernized UI/UX: adaptive vector app launcher icon, monochrome status-bar icon, `MyWorldTypography` + `MyWorldShapes`, pulsing `PartnerAvatar`, circular call control pads in `CallingScreens`, Material Rounded icons and animations across all screens, and 15×15 cross-shaped 2D `LudoBoardView`.
- Verified: Android unit tests (`29/29` executions passing across 8 modules), `:app:assembleDebug` (`116,957,093` bytes), and `:app:assembleRelease` (`53,294,760` bytes, `lintVitalRelease` clean). See `ISSUE_AND_ROOT_CAUSE_REPORT.md`.

---

## Current Milestone: M9 — Hardening, Security Review, Low-End Optimization & Launch Prep (COMPLETE)

| Step | Description | Status | Notes |
| :--- | :--- | :---: | :--- |
| M9.1 | Plan M9 hardening, security audit, low-RAM optimization, & `targetSdk 36` launch checklist | Done | |
| M9.2 | Harden backend (`SecurityConfig` HTTP headers, `application-prod.yml`, `Dockerfile`, `SecurityHardeningTest`) | Done | `SecurityConfig.kt`, `application-prod.yml`, `Dockerfile`, `50/50` backend tests passing |
| M9.3 | Harden Android (`SafeLogger` redaction + tests, low-RAM `BoundedImageLoaderFactory`, full R8 `proguard-rules.pro`, `versionName = 1.0.0`) | Done | `SafeLogger.kt`, `SafeLoggerTest.kt`, `BoundedImageLoaderFactory.kt`, `proguard-rules.pro`, `versionCode=10` |
| M9.4 | Run all backend tests, Android unit tests, `:app:assembleDebug`, and `:app:assembleRelease` (R8 shrink check) | Done | `50/50` backend, `17/17` Android unit tests, `:app:assembleRelease` (`53,225,780` bytes), `:app:assembleDebug` (`115,425,110` bytes) |
| M9.5 | Complete final security/Play Store checklist & finalize all living docs (`README.md`, `DEPLOYMENT.md`, `SECURITY.md`, `TESTING.md`, `PROJECT_STATUS.md`, `CHANGELOG.md`) | Done | All 12 living docs updated |

Previous Milestone M8 Steps (Done): M8.1–M8.6 (`CallDisplayMode`, `CallPipPolicy`, draggable `InAppFloatingCallBubble`, System PiP, `InGameCommunicationBar`, `onTrimMemory` fallback, `16/16` Android, `115,700,809` byte APK).

Previous Milestone M7 Steps (Done): M7.1–M7.6 (`V8`, 4 server-authoritative engines, `GameService`, `Room` v6, `:feature:games` 4 interactive boards, `47/47` backend, `14/14` Android, `115,517,309` byte APK).

---

## Completed Milestones

- [x] **M0:** Discovery, Living Docs, Repo Scaffold & Validation Spikes
- [x] **M1:** App Foundation (Google Sign-In, Couple Space, Single-Use Invites, Unlink, Profile)
- [x] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [x] **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone)
- [x] **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs)
- [x] **M5:** Voice & Video Calling (WebRTC, Signaling, TURN, Foreground Service + `CallStyle`, Handover)
- [x] **M6:** Love Calendar & Virtual Dates (Recurring Milestones, All-Day TZ Safety, Reminders, Virtual Date Planner/Activities)
- [x] **M7:** Multiplayer Games (Ludo, Chess, Snakes & Ladders, Checkers — Server-Authoritative & Reconnectable)
- [x] **M8:** In-Game Communication (Continuous Voice + Optional PiP/Floating Camera with Graceful Fallback)
- [x] **M9:** Hardening & Launch (Low-End Device Profiling, Security Audit, Load Tests, Play Store `targetSdk 36` Readiness)
