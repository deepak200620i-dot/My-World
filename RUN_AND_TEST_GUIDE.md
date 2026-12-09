# Complete Run & Test Guide — My World (`v1.0.0`)

This guide covers everything needed to **start backing services**, **run the Spring Boot backend**, **install the Android app**, **execute automated test suites**, and **manually verify all M0–M9 features end to end** on Windows.

---

## 1. Prerequisites

- **Java 21 LTS** (`JAVA_HOME` configured)
- **Android SDK 36** (already configured in `android/local.properties`)
- **Docker Desktop** (installed at `C:\Users\sonli gupta\AppData\Local\Programs\DockerDesktop\Docker Desktop.exe`)
- **Google OAuth Web Client ID** (Google Cloud Console -> APIs & Services -> Credentials -> OAuth 2.0 Web Application Client ID)
- **Two Android test targets** (two emulators, or two Android 10+ physical devices, or one of each) to test real-time two-partner flows

---

## 2. Start Backing Services (PostgreSQL 16 + MinIO)

### Option A — Docker Compose (Recommended)

1. Start Docker Desktop and wait ~20 seconds until `docker info` succeeds:
   ```powershell
   Start-Process "C:\Users\sonli gupta\AppData\Local\Programs\DockerDesktop\Docker Desktop.exe"
   docker info
   ```

2. Free port `5432` if your Windows `postgresql-x64-18` service is already listening on it (run in an **Administrator PowerShell**):
   ```powershell
   Stop-Service postgresql-x64-18
   ```
   *(Alternative: keep `postgresql-x64-18` running and edit `infra/docker-compose.yml` line 11 from `"5432:5432"` to `"5433:5432"`, then set `$env:DB_URL = "jdbc:postgresql://localhost:5433/myworld"` in Step 3.)*

3. Copy the env file and launch PostgreSQL + MinIO:
   ```powershell
   cd "c:\Users\sonli gupta\Desktop\My World"
   Copy-Item infra\.env.example infra\.env
   docker compose -f infra\docker-compose.yml up -d
   docker compose -f infra\docker-compose.yml ps
   ```
   Verify `myworld-postgres` (`5432`) and `myworld-minio` (`9000`/`9001`) are healthy. `minio-init` automatically provisions the private `myworld-media` bucket.

### Option B — Native Windows PostgreSQL (Skip Docker for Postgres)

If you prefer using your already-running `postgresql-x64-18` service:
1. Create a database `myworld` with user `myworld_dev` / password `change_me_local_postgres` (or pass your own `DB_URL`, `DB_USER`, `DB_PASSWORD`).
2. You still need MinIO (or S3-compatible endpoint) on port `9000` if testing **M4 media/voice uploads**.

---

## 3. Run the Spring Boot Backend

From `c:\Users\sonli gupta\Desktop\My World\backend`:

```powershell
cd "c:\Users\sonli gupta\Desktop\My World\backend"

$env:JWT_SIGNING_SECRET = "replace_with_at_least_32_characters_secret_key"
$env:GOOGLE_CLIENT_IDS = "<YOUR_GOOGLE_WEB_CLIENT_ID>.apps.googleusercontent.com"
$env:MEDIA_S3_ACCESS_KEY = "myworld_minio_dev"
$env:MEDIA_S3_SECRET_KEY = "change_me_local_minio"

# Optional — only needed if testing TURN relay across NATs or licensed external GIFs:
# $env:CALL_TURN_URLS = "turn:your-turn-host:3478"
# $env:CALL_TURN_SHARED_SECRET = "your-turn-hmac-secret"
# $env:GIPHY_API_KEY = "your-giphy-api-key"

.\gradlew.bat bootRun --no-daemon
```

> [!TIP]
> On 8 GB RAM Windows machines running Docker Desktop + an Android Emulator, running via the standalone JAR avoids keeping a Gradle JVM alive alongside Spring Boot:
> ```powershell
> .\gradlew.bat bootJar --no-daemon --max-workers=1
> java -Xmx384m -XX:MaxMetaspaceSize=192m -XX:TieredStopAtLevel=1 -jar build\libs\myworld-backend-0.1.0-SNAPSHOT.jar
> ```

Flyway will automatically apply all migrations `V1` through `V8` on startup.

Verify the API is healthy:
```powershell
Invoke-RestMethod http://localhost:8080/api/v1/system/health
# Expected: app = "My World", status = "UP"
```

---

## 4. Expose Local Backend Over HTTPS for Android

Because `android/app/src/main/res/xml/network_security_config.xml` enforces HTTPS (`cleartextTrafficPermitted="false"`), Android rejects plain `http://` traffic.

Start a quick local TLS reverse proxy or tunnel in front of `http://localhost:8080`, for example:
- **ngrok:** `ngrok http 8080` -> copy the `https://....ngrok-free.app` URL
- **Cloudflare Tunnel:** `cloudflared tunnel --url http://localhost:8080`
- **Caddy (local TLS):** proxy `https://localhost:8443` -> `http://localhost:8080`

---

## 5. Configure, Build & Install the Android App

1. Update `android/local.properties` (gitignored — do not commit credentials):
   ```properties
   sdk.dir=C\:\\Users\\sonli gupta\\AppData\\Local\\Android\\Sdk
   MYWORLD_API_BASE_URL=https://<your-https-tunnel-or-proxy-url>
   MYWORLD_GOOGLE_WEB_CLIENT_ID=<YOUR_GOOGLE_WEB_CLIENT_ID>.apps.googleusercontent.com
   ```
   *(Optional: place Firebase `google-services.json` in `android/app/` and Firebase Admin credentials on the backend if testing background FCM push delivery while the app is closed.)*

2. Stop idle daemons and install the debug APK onto connected devices/emulators:
   ```powershell
   cd "c:\Users\sonli gupta\Desktop\My World\android"
   adb devices
   .\gradlew.bat --stop
   .\gradlew.bat :app:installDebug --no-daemon --max-workers=1
   ```
   *(If two devices/emulators are attached, install to both using Android Studio or `adb -s <serial> install -r app\build\outputs\apk\debug\app-debug.apk`.)*

3. Build the R8-minified Release APK (verifies ProGuard keep rules & `lintVitalRelease`):
   ```powershell
   .\gradlew.bat --stop
   .\gradlew.bat :app:assembleRelease --no-daemon --max-workers=1
   ```
   Output APK: `android/app/build/outputs/apk/release/app-release-unsigned.apk`

---

## 6. Automated Test Suite Commands

Run these sequentially on Windows (`--no-daemon --max-workers=1` keeps JVM heap & native commit memory bounded):

### Backend Tests (JUnit 5 + MockMvc)
```powershell
cd "c:\Users\sonli gupta\Desktop\My World\backend"
.\gradlew.bat test --max-workers=1 --no-daemon
```
Covers all 19 backend test suites (`50` unit/controller tests):
- `AuthServiceTest`, `JwtServiceTest`, `CoupleServiceTest`, `CoupleSettingsTest`
- `MoodServiceTest`, `MessageServiceTest`, `DeleteForEveryonePolicyTest`, `StompAuthChannelInterceptorTest`, `NotificationServiceTest`
- `MediaServiceTest`, `MagicByteValidatorTest`, `ExpressionsServiceTest`
- `CallServiceTest`, `CalendarServiceTest`, `VirtualDateServiceTest`
- `GameEnginesTest` (Chess, Checkers, Ludo, Snakes & Ladders), `GameServiceTest`
- `SecurityHardeningTest`, `SystemHealthControllerTest`

### Android Unit Tests
```powershell
cd "c:\Users\sonli gupta\Desktop\My World\android"
.\gradlew.bat --stop
.\gradlew.bat :core:model:test :core:common:testDebugUnitTest :core:network:testDebugUnitTest :core:database:testDebugUnitTest :feature:home:testDebugUnitTest :feature:together:testDebugUnitTest :feature:games:testDebugUnitTest --no-daemon --max-workers=1
```
Covers all 8 Android unit test classes (`17` tests):
- `BackoffCalculatorTest`, `SafeLoggerTest`, `OutboxReconcilerTest`, `CallPipPolicyTest`
- `AuthNetworkingTest`, `LoveClockCalculatorTest`, `CalendarOccurrenceHelperTest`, `GameViewHelperTest`

*(Physical device instrumentation tests / Macrobenchmark can be run via Android Studio when an Android 10+ device is attached via USB.)*

---

## 7. End-to-End Manual Verification Matrix (Two Partners)

Sign in with **Partner A** on Device 1 and **Partner B** on Device 2:

1. **Linking & Settings (M1–M2):**
   - Partner A creates a Couple Space -> gets single-use `MW-XXXX-XXXX` invite code.
   - Partner B joins with the code; verify a third account cannot join (`COUPLE_FULL`) or access APIs (`403`).
   - Edit **Love Clock** date + switch themes across the 6 Love Clock themes and 5 Chat themes; confirm shared nicknames & partner moods sync live.
2. **Messaging & Offline Outbox (M3):**
   - Put Device 1 in Airplane Mode, send 3 messages -> verify `PENDING` state, turn Wi-Fi back on -> verify automatic flush via `MessageOutboxWorker` & monotonic ordering without duplicates.
   - Test **Delete for Everyone** within 10 minutes after Partner B reads a message, and verify expiry/rejection after 10 minutes.
   - Toggle **Read Receipts** / **Typing Indicators** off in **Settings** -> verify partner sees neither.
3. **Media, Voice Notes & Stickers (M4):**
   - Send a photo (verify EXIF GPS stripped), record a voice note (AAC `.m4a`), send a sticker from the curated 8-category picker, and toggle favorites.
   - Test a file > 10 MB to verify multipart upload path and confirm files > 200 MB are rejected cleanly.
4. **Love Calendar & Virtual Dates (M6):**
   - Create an **All-Day** `ANNUAL` anniversary; temporarily change Device 2 timezone -> confirm the calendar date does **not** shift by a day.
   - Verify the **Upcoming Together** card updates on Home.
   - Schedule a Virtual Date, tap **Start Date** -> confirm microphone and camera stay **off** until explicitly tapped. Test Prompts, Quiz, Sketch canvas, and Checklists, then **Finish Date** and inspect **Date Log**.
5. **Multiplayer Games & In-Game Voice / PiP (M5, M7, M8):**
   - Launch **Chess**, **Checkers**, **Ludo**, and **Snakes & Ladders** from the **Games** lobby; attempt an illegal move or out-of-turn tap to verify server rejection.
   - Force-stop Device 1 mid-match and reopen -> confirm board state restores cleanly via Room + REST reconciliation.
   - During a match, tap **Voice Call** or **Video** in the in-game bar -> verify floating call bubble hovers cleanly without blocking board taps, survives switching tabs (**Games -> Chat -> Home -> Games**), enters system **PiP** on Home button when video is active, and falls back smoothly to voice-only if camera permission is denied.
6. **Unlink & Account Deletion (M1, M9):**
   - Test **Unlink Couple Space** and **Delete Account** in **Settings**.

---

## 8. Troubleshooting (Windows)

- **`open //./pipe/dockerDesktopLinuxEngine: The system cannot find the file specified`** -> Docker Desktop is closed; launch `C:\Users\sonli gupta\AppData\Local\Programs\DockerDesktop\Docker Desktop.exe` and wait for the engine to initialize.
- **Port `5432` already in use** -> Stop Windows service `postgresql-x64-18` (Admin PowerShell: `Stop-Service postgresql-x64-18`) or remap Postgres to `5433` in `infra/docker-compose.yml`.
- **Android HTTP / network error connecting to backend** -> Ensure `MYWORLD_API_BASE_URL` uses `https://` (not `http://`), because release/default network security config disables cleartext HTTP.
- **Gradle JVM crash on 8 GB RAM Windows laptops** -> Always run `.\gradlew.bat --stop` before big Android builds and keep `--no-daemon --max-workers=1`.
- **WebRTC call connects on same Wi-Fi but fails across cellular/NAT** -> Configure `CALL_TURN_URLS` and `CALL_TURN_SHARED_SECRET` pointing to a running Coturn/TURN server.
