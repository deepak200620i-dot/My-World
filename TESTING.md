# Testing Strategy — My World

## 1. Test Pyramid & Quality Gates

| Layer | Tooling | Mandatory Coverage |
| :--- | :--- | :--- |
| **Backend Unit** | JUnit 5, MockK | Love Clock/Calendar TZ math, 10-min-after-seen delete policy, invite hashing, Chess/Checkers/Ludo/Snakes & Ladders rule engines |
| **Backend Integration** | JUnit 5 + Testcontainers (PostgreSQL 16 + MinIO) | Flyway migrations, atomic 2-member couple linking race, `client_message_id` idempotency, cursor sync, cross-couple `403` isolation |
| **Android Unit** | JUnit 5/4, Turbine, Coroutines Test | Room outbox state machine, exponential backoff + jitter, cursor reconciliation, deduplication, ViewModel UDF states |
| **Android Instrumented** | Room Migration Test, WorkManager Test | DB migrations, offline-to-online worker flush, Compose UI loading/empty/error/offline states, TalkBack & 200% font scale |
| **Low-End Device Profiling** | Macrobenchmark, Perfetto, Android Profiler | Cold start p50/p95, frame time (<16.6 ms target), peak RSS/Java heap during 500+ chat scroll + images + calls |
| **Network & OS Resilience** | Physical Devices + `adb` fault injection | Airplane toggle, Wi-Fi <-> 4G handover, `am kill` process death, Doze (`dumpsys deviceidle`), force-stop recovery, revoked permissions |
| **Backend Load** | k6 / Gatling | Concurrent WebSocket sessions, message bursts, multipart upload presign throughput |

## 2. Commands to Run

### Backend
```powershell
cd backend
.\gradlew.bat test
```

### Android
```powershell
cd android
.\gradlew.bat :app:assembleDebug testDebugUnitTest
```

### Reporting Rule
No test or check may ever be reported as passing unless the exact command was executed after the final edit and observed to pass.
