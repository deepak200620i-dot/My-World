# My World — Engineering Progress Tracker

**Working Repo:** `c:\Users\sonli gupta\Desktop\My World`  
**Canonical Specification:** `Couple_Companion_Project_Blueprint.docx`  
**Last Updated:** 2026-12-06

---

## Current Milestone: M3 — Messaging MVP (COMPLETE — Awaiting Owner Sign-Off for M4)

| Step | Description | Status | Notes |
| :--- | :--- | :---: | :--- |
| M3.1 | Design M3 durable inbox, monotonic sequence, receipts, STOMP WS, FCM wake-up, and 10-min delete policy | Done | |
| M3.2 | Implement backend Flyway `V4`, `messaging`, `realtime` (STOMP + couple topic auth), `notifications` (FCM + prefs), and privacy toggles | Done | `MessageService`, `MessageController`, `WebSocketConfig`, `NotificationService`, `V4` migration |
| M3.3 | Write & run backend M3 unit and WebMvc tests | Done | 28/28 backend tests passing (`MessageServiceTest` 3, `NotificationServiceTest` 1, `StompAuthChannelInterceptorTest` 1) |
| M3.4 | Implement Android Room v3 (`MIGRATION_2_3`), `ChatRepository`, `MessageOutboxWorker`, and STOMP `ChatWebSocketClient` | Done | Room v3 migration, Paging 3 `MessageDao`, `ChatWebSocketClient`, `ChatRepository` |
| M3.5 | Implement `:core:notifications` (`FirebaseMessagingService`, `SyncMessagesWorker`, diagnostics), `:feature:chat` Paging 3 timeline, and `:feature:settings` privacy/notifications | Done | Paging 3 timeline, receipts, reply/copy/delete, FCM wake-up + diagnostics |
| M3.6 | Build Android debug APK, run all unit tests, and update living docs | Done | `:app:assembleDebug` passed (`65,444,754` bytes); Android unit tests 9/9 passed |

---

## Completed Milestones

- [x] **M0:** Discovery, Living Docs, Repo Scaffold & Validation Spikes
- [x] **M1:** App Foundation (Google Sign-In, Couple Space, Single-Use Invites, Unlink, Profile)
- [x] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [x] **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone)
- [ ] **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs)
- [ ] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [ ] **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone)
- [ ] **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs)
- [ ] **M5:** Voice & Video Calling (WebRTC, Signaling, TURN, Foreground Service + `CallStyle`, Handover)
- [ ] **M6:** Love Calendar & Virtual Dates (Recurring Milestones, All-Day TZ Safety, Reminders, Virtual Date Planner/Activities)
- [ ] **M7:** Multiplayer Games (Ludo, Chess, Snakes & Ladders, Checkers — Server-Authoritative & Reconnectable)
- [ ] **M8:** In-Game Communication (Continuous Voice + Optional PiP/Floating Camera with Graceful Fallback)
- [ ] **M9:** Hardening & Launch (Low-End Device Profiling, Security Audit, Load Tests, Play Store `targetSdk 36` Readiness)
