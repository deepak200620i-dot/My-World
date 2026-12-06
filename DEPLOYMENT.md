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

## 2. Production Environments (Planned for M9)
- **Backend:** Containerized Spring Boot modular monolith behind TLS-terminating load balancer/reverse proxy.
- **Database:** Managed PostgreSQL 16 with automated daily snapshots + point-in-time recovery (PITR) and tested restore drills.
- **Media Storage:** Private S3-compatible storage (AWS S3 or Cloudflare R2) with lifecycle policies for orphan unconfirmed uploads (24h abort/expire) and cloud billing alerts (critical because v1.0 has no hard couple storage quota and supports 200 MB uploads).
- **RTC / TURN:** Managed TURN/SFU or Coturn cluster with ephemeral HMAC credentials (validated in M0/M5).
- **Observability:** Structured JSON logs (PII-redacted), Prometheus/OpenTelemetry metrics, crash/ANR reporting (Firebase Crashlytics), and alerting on error spikes, sync failures, and storage/TURN egress.

## 3. Release Policy Checklist
- `targetSdk = 36` (Android 16) validated against Google Play Console policy.
- `USE_FULL_SCREEN_INTENT` & `FOREGROUND_SERVICE_PHONE_CALL` declarations prepared before M5/M9 submission.
- Privacy Policy, Terms of Service, Data Safety form, and in-app Account Deletion URL verified.
