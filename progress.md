# My World — Engineering Progress Tracker

**Working Repo:** `c:\Users\sonli gupta\Desktop\My World`  
**Canonical Specification:** `Couple_Companion_Project_Blueprint.docx`  
**Last Updated:** 2026-12-06

---

## Current Milestone: M6 — Love Calendar & Virtual Dates (COMPLETE — Awaiting Owner Sign-Off for M7)

| Step | Description | Status | Notes |
| :--- | :--- | :---: | :--- |
| M6.1 | Plan M6 Love Calendar & Virtual Dates and add Flyway `V7` schema extensions | Done | Added `V7__m6_calendar_and_virtual_dates.sql` |
| M6.2 | Implement backend `calendar/` (`CalendarService`, `VirtualDateService`, `CalendarAndDatesController`) & STOMP broadcasts | Done | `CalendarAndDatesEntities.kt`, `CalendarService.kt`, `VirtualDateService.kt`, `CalendarAndDatesController.kt`, `NotificationService.notifyCalendarUpdate` |
| M6.3 | Write & run backend M6 unit tests (`CalendarServiceTest`, `VirtualDateServiceTest`) | Done | 42/42 backend tests passing (`CalendarServiceTest` 3, `VirtualDateServiceTest` 2) |
| M6.4 | Implement Android `:core:model`, Room v5 (`MIGRATION_4_5`), `:core:network` `TogetherRepository`, & `:core:notifications` reminders | Done | `TogetherModels.kt`, `MyWorldDatabase` v5, `TogetherRepository.kt`, `CalendarReminderScheduler.kt` |
| M6.5 | Build `:feature:together` (Love Calendar + Virtual Dates + interactive activities), `:feature:home` upcoming card, & `:app` wiring | Done | `TogetherViewModel.kt`, `TogetherScreen.kt`, `UpcomingTogetherCard`, `SessionViewModel` & `MainActivity` |
| M6.6 | Write & run Android M6 unit tests, build debug APK, and update living docs | Done | `:app:assembleDebug` passed (`115,440,177` bytes); Android unit tests `11/11` passed |

Previous Milestone M5 Steps (Done): M5.1–M5.6 (`TurnCredentialService`, `CallService`, `CallController`, `V6`, `:feature:calling`, `ActiveCallOverlay`, `37/37` backend, `9/9` Android, `114,556,734` byte APK).

---

## Completed Milestones

- [x] **M0:** Discovery, Living Docs, Repo Scaffold & Validation Spikes
- [x] **M1:** App Foundation (Google Sign-In, Couple Space, Single-Use Invites, Unlink, Profile)
- [x] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [x] **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone)
- [x] **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs)
- [x] **M5:** Voice & Video Calling (WebRTC, Signaling, TURN, Foreground Service + `CallStyle`, Handover)
- [x] **M6:** Love Calendar & Virtual Dates (Recurring Milestones, All-Day TZ Safety, Reminders, Virtual Date Planner/Activities)
- [ ] **M7:** Multiplayer Games (Ludo, Chess, Snakes & Ladders, Checkers — Server-Authoritative & Reconnectable)
- [ ] **M8:** In-Game Communication (Continuous Voice + Optional PiP/Floating Camera with Graceful Fallback)
- [ ] **M9:** Hardening & Launch (Low-End Device Profiling, Security Audit, Load Tests, Play Store `targetSdk 36` Readiness)
