# My World — Engineering Progress Tracker

**Working Repo:** `c:\Users\sonli gupta\Desktop\My World`  
**Canonical Specification:** `Couple_Companion_Project_Blueprint.docx`  
**Last Updated:** 2026-12-06

---

## Current Milestone: M8 — In-Game Communication: Continuous Voice & Floating/PiP Video (COMPLETE — Awaiting Owner Sign-Off for M9)

| Step | Description | Status | Notes |
| :--- | :--- | :---: | :--- |
| M8.1 | Plan M8 in-game calling architecture & extend `:core:model` (`CallDisplayMode`, `CallPipPolicy`) | Done | `CallModels.kt`, `CallPipPolicyTest.kt` |
| M8.2 | Upgrade `WebRtcCallController` with display modes (`FULL_SCREEN`, `IN_APP_FLOATING`, `SYSTEM_PIP`), remote-video state, & low-memory/camera audio-only fallback | Done | Added `setDisplayMode`, `downgradeToAudioOnly`, `onMemoryPressure`, safe sink swap |
| M8.3 | Build draggable `InAppFloatingCallBubble`, fullscreen `Minimize`, & clean `SystemPipCallContent` in `:feature:calling` | Done | `CallingScreens.kt` (draggable bubble + System PiP + audio-only fallback banner) |
| M8.4 | Wire live In-Game Voice/Video controls in `:feature:games` + continuous non-dropping cross-tab call behavior | Done | `InGameCommunicationBar` in `GamesScreen.kt`, continuous `SessionViewModel.callController` |
| M8.5 | Enable `supportsPictureInPicture` in `AndroidManifest.xml`, wire `MainActivity` `onUserLeaveHint`/`onPictureInPictureModeChanged`/memory trim | Done | `AndroidManifest.xml`, `MainActivity.kt` PiP + `onTrimMemory` downgrade |
| M8.6 | Write & run Android M8 unit tests + backend regression tests, build debug APK, and update living docs | Done | `:app:assembleDebug` passed (`115,700,809` bytes); Android unit tests `16/16` passed |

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
- [ ] **M9:** Hardening & Launch (Low-End Device Profiling, Security Audit, Load Tests, Play Store `targetSdk 36` Readiness)
