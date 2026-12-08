# My World — Engineering Progress Tracker

**Working Repo:** `c:\Users\sonli gupta\Desktop\My World`  
**Canonical Specification:** `Couple_Companion_Project_Blueprint.docx`  
**Last Updated:** 2026-12-06

---

## Current Milestone: M5 — Voice & Video Calling (COMPLETE — Awaiting Owner Sign-Off for M6)

| Step | Description | Status | Notes |
| :--- | :--- | :---: | :--- |
| M5.1 | Verify WebRTC artifact (`io.github.webrtc-sdk:android:150.7871.09`) & plan M5 calling, TURN, and Android FGS/`CallStyle` | Done | |
| M5.2 | Implement backend Flyway `V6`, `calling` (`TurnCredentialService`, `CallService`, `CallController`), STOMP signal relay, and high-priority `CALL_RING` FCM | Done | `TurnCredentialService`, `CallService`, `CallController`, `V6` migration |
| M5.3 | Write & run backend M5 unit tests | Done | 37/37 backend tests passing (`CallServiceTest` 3) |
| M5.4 | Implement Android `:feature:calling` (`WebRtcCallManager`, `CallAudioController`, `ActiveCallForegroundService`, `CallNotificationHelper`, network handover ICE restart) | Done | `WebRtcCallController`, `CallAudioController`, `ActiveCallForegroundService`, `CallNotificationHelper` |
| M5.5 | Build Calling screen UI, incoming call ring banner/actions, Chat/Home/Together call triggers, and wire `:app` | Done | `ActiveCallOverlay`, contextual mic/camera permission prompts, FCM `CALL_RING`, Chat Call/Video triggers |
| M5.6 | Build Android debug APK, run all unit tests, and update living docs | Done | `:app:assembleDebug` passed (`114,556,734` bytes); Android unit tests 9/9 passed |

---

## Completed Milestones

- [x] **M0:** Discovery, Living Docs, Repo Scaffold & Validation Spikes
- [x] **M1:** App Foundation (Google Sign-In, Couple Space, Single-Use Invites, Unlink, Profile)
- [x] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [x] **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone)
- [x] **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs)
- [x] **M5:** Voice & Video Calling (WebRTC, Signaling, TURN, Foreground Service + `CallStyle`, Handover)
- [ ] **M6:** Love Calendar & Virtual Dates (Recurring Milestones, All-Day TZ Safety, Reminders, Virtual Date Planner/Activities)
- [ ] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [ ] **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone)
- [ ] **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs)
- [ ] **M5:** Voice & Video Calling (WebRTC, Signaling, TURN, Foreground Service + `CallStyle`, Handover)
- [ ] **M6:** Love Calendar & Virtual Dates (Recurring Milestones, All-Day TZ Safety, Reminders, Virtual Date Planner/Activities)
- [ ] **M7:** Multiplayer Games (Ludo, Chess, Snakes & Ladders, Checkers — Server-Authoritative & Reconnectable)
- [ ] **M8:** In-Game Communication (Continuous Voice + Optional PiP/Floating Camera with Graceful Fallback)
- [ ] **M9:** Hardening & Launch (Low-End Device Profiling, Security Audit, Load Tests, Play Store `targetSdk 36` Readiness)
