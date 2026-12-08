# Deployment & Operations — My World

## 1. Local Development Environment
Managed via `infra/docker-compose.yml`:
- **PostgreSQL 16** (port `5432`)
- **MinIO** S3-compatible object storage (API port `9000`, Console `9001`) + auto-provisioned private `myworld-media` bucket.

### Start Services
```powershell
Copy-Item infra/.env.example infra/.env
docker compose -f infra/docker-compose.yml up -d
```

## 2. Production Environments (M9 Configured)
- **Backend Container (`backend/Dockerfile` + `application-prod.yml`):** Multi-stage Java 21 JRE Alpine image running as non-root `myworld` user, graceful shutdown, gzip compression, restricted Actuator health endpoint, and Flyway schema validation (`ddl-auto: validate`) behind a TLS-terminating reverse proxy.
- **Database:** Managed PostgreSQL 16 with automated daily snapshots + point-in-time recovery (PITR) and tested restore drills.
- **Media Storage:** Private S3-compatible storage (AWS S3 or Cloudflare R2) with lifecycle policies for orphan unconfirmed uploads (24h abort/expire) and cloud billing alerts (critical because v1.0 has no hard couple storage quota and supports 200 MB uploads).
- **RTC / TURN:** Managed TURN/SFU or Coturn cluster with ephemeral HMAC credentials (validated in M0/M5).
- **Observability:** Structured logs (PII-redacted), Actuator `/actuator/health` probes, crash/ANR monitoring on rollout, and alerting on error spikes, sync failures, and storage/TURN egress.

## 3. Google Play Release Checklist (`targetSdk = 36` / Android 16)
- `applicationId = "com.myworld.app"`, `minSdk = 29`, `targetSdk = 36`, `versionCode = 10`, `versionName = "1.0.0"`.
- `isMinifyEnabled = true` and `isShrinkResources = true` configured with `android/app/proguard-rules.pro` (keeping WebRTC JNI, kotlinx.serialization, Room, Hilt/WorkManager workers, and Credential Manager).
- Foreground service declarations: `foregroundServiceType="microphone|camera"` on `ActiveCallForegroundService` + explicit runtime `RECORD_AUDIO`/`CAMERA` permission prompts before call or mic/cam activation.
- Picture-in-Picture (`supportsPictureInPicture="true"`) & `configChanges` declared for `MainActivity`, with graceful fallback to in-app floating bubble / audio-only calling on unsupported or low-RAM devices.
- Privacy Policy, Terms of Service, Play Data Safety form (Google Sign-In, media, call telemetry), release keystore signing via CI/env secrets (never committed), and verified in-app `DELETE /users/me` account deletion workflow.
