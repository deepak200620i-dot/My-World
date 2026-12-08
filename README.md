# My World

**My World** is an Android-first, private shared digital space for couples—designed especially for long-distance partners to communicate reliably, share media, track their relationship with a signature Love Clock, maintain a shared Love Calendar, share Mood Statuses, plan Virtual Dates, and play multiplayer games together.

Canonical product specification: `Couple_Companion_Project_Blueprint.docx`.

## Repository Structure

```text
My World/
├── Couple_Companion_Project_Blueprint.docx   # Canonical product spec
├── progress.md                               # Step-by-step live execution tracker
├── README.md                                 # Project overview & quickstart
├── PROJECT_STATUS.md                         # Milestone checklist, debt & open items
├── ARCHITECTURE.md                           # System, Android & Backend architecture + ADRs
├── DATABASE_SCHEMA.md                        # PostgreSQL & Room schema design
├── API_DOCUMENTATION.md                      # Versioned REST API contracts
├── WEBSOCKET_EVENTS.md                       # Real-time STOMP/WebSocket contracts
├── SECURITY.md                               # Auth, ABAC, media security & privacy rules
├── TESTING.md                                # Test strategy, device matrix & commands
├── DEPLOYMENT.md                             # Local Docker & cloud deployment runbook
├── DECISIONS.md                              # Product & Architecture Decision Records
├── CHANGELOG.md                              # Release & milestone changelog
├── infra/                                    # Local PostgreSQL + MinIO Docker Compose
├── backend/                                  # Spring Boot (Kotlin, Java 21) modular monolith
└── android/                                  # Multi-module Jetpack Compose Android app
```

## Tech Stack Baseline
- **Android:** Kotlin, Jetpack Compose, Material 3, MVVM/UDF, Hilt, Room, WorkManager, Paging 3, Coil, FCM, WebRTC (`minSdk = 29` / Android 10, `targetSdk = 36` / Android 16).
- **Backend:** Spring Boot 3.4 (Kotlin, Java 21 LTS), PostgreSQL 16, Flyway, WebSocket/STOMP, S3-compatible private object storage (MinIO locally), Firebase Admin SDK.

## Quick Commands (Local Development)

### Start Local Backing Services (PostgreSQL + MinIO)
```powershell
Copy-Item infra/.env.example infra/.env
docker compose -f infra/docker-compose.yml up -d
```

### Build & Test Backend
```powershell
cd backend
.\gradlew.bat test
```

### Build & Test Android (Debug & R8 Release)
```powershell
cd android
.\gradlew.bat :core:model:test :core:common:testDebugUnitTest :core:network:testDebugUnitTest :core:database:testDebugUnitTest :feature:home:testDebugUnitTest :feature:together:testDebugUnitTest :feature:games:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```
