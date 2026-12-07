# My World — Engineering Progress Tracker

**Working Repo:** `c:\Users\sonli gupta\Desktop\My World`  
**Canonical Specification:** `Couple_Companion_Project_Blueprint.docx`  
**Last Updated:** 2026-12-06

---

## Current Milestone: M4 — Media & Expressions (COMPLETE — Awaiting Owner Sign-Off for M5)

| Step | Description | Status | Notes |
| :--- | :--- | :---: | :--- |
| M4.1 | Plan 200 MB S3 multipart uploads, magic-byte MIME validation, voice notes, curated stickers & GIF proxy | Done | |
| M4.2 | Implement backend Flyway `V5`, `media` (S3 presigner + `MagicByteValidator`), `expressions` (curated packs + favorites), and media/sticker message support | Done | `MediaService`, `MagicByteValidator`, `S3ObjectStorageAdapter`, `ExpressionsService` |
| M4.3 | Write & run backend M4 unit tests | Done | 34/34 backend tests passing (`MagicByteValidatorTest` 2, `MediaServiceTest` 3, `ExpressionsServiceTest` 1) |
| M4.4 | Implement Android Room v4 (`MIGRATION_3_4`), `:core:media` (EXIF-stripped `ImageCompressor`, `VoiceNoteRecorder`/`Player`, streaming `ChunkedMediaTransferManager`), and `ChatRepository` media flow | Done | Room v4, `ImageCompressor`, `VoiceNoteRecorder`/`Player`, `StreamingMediaUploader`, `ChatRepository` media & signed URL cache |
| M4.5 | Implement Chat attachment tray, voice recorder UI, media bubbles, avatar upload, and Sticker/GIF picker | Done | Photo/Video/File pickers, contextual `RECORD_AUDIO`, upload progress, inline media/voice/sticker bubbles, Sticker & GIF picker |
| M4.6 | Build Android debug APK, run all unit tests, and update living docs | Done | `:app:assembleDebug` passed (`65,706,918` bytes); Android unit tests 9/9 passed |

---

## Completed Milestones

- [x] **M0:** Discovery, Living Docs, Repo Scaffold & Validation Spikes
- [x] **M1:** App Foundation (Google Sign-In, Couple Space, Single-Use Invites, Unlink, Profile)
- [x] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [x] **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone)
- [x] **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs)
- [ ] **M5:** Voice & Video Calling (WebRTC, Signaling, TURN, Foreground Service + `CallStyle`, Handover)
- [ ] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [ ] **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone)
- [ ] **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs)
- [ ] **M5:** Voice & Video Calling (WebRTC, Signaling, TURN, Foreground Service + `CallStyle`, Handover)
- [ ] **M6:** Love Calendar & Virtual Dates (Recurring Milestones, All-Day TZ Safety, Reminders, Virtual Date Planner/Activities)
- [ ] **M7:** Multiplayer Games (Ludo, Chess, Snakes & Ladders, Checkers — Server-Authoritative & Reconnectable)
- [ ] **M8:** In-Game Communication (Continuous Voice + Optional PiP/Floating Camera with Graceful Fallback)
- [ ] **M9:** Hardening & Launch (Low-End Device Profiling, Security Audit, Load Tests, Play Store `targetSdk 36` Readiness)
