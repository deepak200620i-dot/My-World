# My World — Engineering Progress Tracker

**Working Repo:** `c:\Users\sonli gupta\Desktop\My World`  
**Canonical Specification:** `Couple_Companion_Project_Blueprint.docx`  
**Last Updated:** 2026-12-06

---

## Current Milestone: M0 — Discovery, Architecture & Validation (COMPLETE — Awaiting Owner Sign-Off for M1)

| Step | Description | Status | Notes |
| :--- | :--- | :---: | :--- |
| M0.1 | Read complete Blueprint & Master Prompt; produce 18-point architecture & product analysis | Done | Approved by owner |
| M0.2 | Record confirmed product decisions (Google Sign-In, TLS+At-Rest, Shared Nicknames, Full v1.0 scope, Android 10 `minSdk=29`, 200 MB max upload, Delete-for-Everyone <=10m after seen, App Name: My World) | Done | Recorded in `DECISIONS.md` |
| M0.3 | Inspect local dev environment (Java 21, Git, Docker Desktop, Android SDK `android-36`, Gradle 8.14.3 cache) | Done | Docker daemon stopped locally; no physical phone attached yet |
| M0.4 | Initialize `.gitignore`, `progress.md`, and all 11 living project documents | Done | All 12 markdown files + `.gitignore` created at repo root |
| M0.5 | Scaffold local infrastructure (`infra/docker-compose.yml` for PostgreSQL 16 + MinIO) and Spring Boot modular monolith skeleton (`backend/`) | Done | Flyway `V1__init_core_schema.sql`, `SecurityConfig`, `SystemHealthController`, `DeleteForEveryonePolicy`; `backend` unit/MVC tests (7/7) passed |
| M0.6 | Scaffold multi-module Jetpack Compose Android project (`android/`) with `minSdk=29`, `targetSdk=36`, design tokens, Room outbox & navigation shell | Done | 15 Gradle modules (`:app`, 7 `:core:*`, 7 `:feature:*`), `OutboxReconciler`, `LoveClockCalculator`, `MyWorldTheme`, 5-tab shell |
| M0.7 | Execute M0 validation builds & tests (`backend` tests, `android` debug APK + unit tests) and update docs | Done | `:app:assembleDebug` passed (`app-debug.apk`); Android unit tests (4/4) & Backend tests (7/7) passed |

---

## Upcoming Milestones (Blueprint §10)

- [x] **M0:** Discovery, Living Docs, Repo Scaffold & Validation Spikes
- [ ] **M1:** App Foundation (Google Sign-In, Couple Space, Single-Use Invites, Unlink, Profile)
- [ ] **M2:** Home & Shared Settings (Love Clock + Themes, Partner Avatars, Mood Status, Shared Chat Theme & Nicknames)
- [ ] **M3:** Messaging MVP (Durable Text Chat, Room Outbox, Idempotency, Receipts, Cursor Sync, FCM, Delete-for-Everyone)
- [ ] **M4:** Media & Expressions (200 MB Multipart Uploads, Voice Notes, Video/Files, Curated Stickers + Licensed GIFs)
- [ ] **M5:** Voice & Video Calling (WebRTC, Signaling, TURN, Foreground Service + `CallStyle`, Handover)
- [ ] **M6:** Love Calendar & Virtual Dates (Recurring Milestones, All-Day TZ Safety, Reminders, Virtual Date Planner/Activities)
- [ ] **M7:** Multiplayer Games (Ludo, Chess, Snakes & Ladders, Checkers — Server-Authoritative & Reconnectable)
- [ ] **M8:** In-Game Communication (Continuous Voice + Optional PiP/Floating Camera with Graceful Fallback)
- [ ] **M9:** Hardening & Launch (Low-End Device Profiling, Security Audit, Load Tests, Play Store `targetSdk 36` Readiness)
