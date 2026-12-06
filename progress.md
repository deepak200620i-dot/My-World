# My World — Engineering Progress Tracker

**Working Repo:** `c:\Users\sonli gupta\Desktop\My World`  
**Canonical Specification:** `Couple_Companion_Project_Blueprint.docx`  
**Last Updated:** 2026-12-06

---

## Current Milestone: M1 — App Foundation (COMPLETE — Awaiting Owner Sign-Off for M2)

| Step | Description | Status | Notes |
| :--- | :--- | :---: | :--- |
| M1.1 | Verify local Docker status & finalize M1 auth/invite/unlink design | Done | Docker Desktop stopped locally; unit + MockMvc + Testcontainers integration suites created |
| M1.2 | Implement backend `identity` (Google ID token verification, JWT + rotating refresh tokens, `/users/me`, rate limiting) & Flyway `V2` | Done | `JwtService`, `AuthService`, `UserService`, `RateLimiter`, `V2` migration |
| M1.3 | Implement backend `couple` (CoupleSpace creation, SHA-256 single-use invites, atomic 2-member join, authorization guard, unlink) | Done | `InviteCodeGenerator`, `CoupleAuthorizationService`, `CoupleService`, `CoupleController` |
| M1.4 | Run backend unit & WebMvc/service tests | Done | 18/18 tests passing (`CoupleServiceTest` 5, `AuthServiceTest` 3, `JwtServiceTest` 3, `DeleteForEveryonePolicyTest` 5, `SystemHealthControllerTest` 2) |
| M1.5 | Implement Android `:core:network` auth/Keystore vault, `:feature:auth-linking`, `:feature:settings`, and `:app` session gate | Done | Credential Manager Google Sign-In, AES-256-GCM Keystore `TokenStore`, OkHttp 401 refresh authenticator, linking & settings UI |
| M1.6 | Build & test Android APK + unit tests, update living docs | Done | `:app:assembleDebug` passed (`63,485,492` bytes); Android unit tests 6/6 passed |

---

## Completed Milestones

- [x] **M0:** Discovery, Living Docs, Repo Scaffold & Validation Spikes
- [x] **M1:** App Foundation (Google Sign-In, Couple Space, Single-Use Invites, Unlink, Profile)
- [ ] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [ ] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [ ] **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone)
- [ ] **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs)
- [ ] **M5:** Voice & Video Calling (WebRTC, Signaling, TURN, Foreground Service + `CallStyle`, Handover)
- [ ] **M6:** Love Calendar & Virtual Dates (Recurring Milestones, All-Day TZ Safety, Reminders, Virtual Date Planner/Activities)
- [ ] **M7:** Multiplayer Games (Ludo, Chess, Snakes & Ladders, Checkers — Server-Authoritative & Reconnectable)
- [ ] **M8:** In-Game Communication (Continuous Voice + Optional PiP/Floating Camera with Graceful Fallback)
- [ ] **M9:** Hardening & Launch (Low-End Device Profiling, Security Audit, Load Tests, Play Store `targetSdk 36` Readiness)
