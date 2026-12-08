# Security & Privacy Architecture — My World

## 1. Threat Model & Non-Negotiable Rules
Every conversation, photo, video, voice note, mood status, calendar entry, and call is strictly private to the **two linked partners** of a `CoupleSpace`.

### Controls Enforced Across Every Layer
1. **Authentication:** Google Sign-In verified server-side via Google public JWKS (`GoogleIdTokenVerifier`). App issues short-lived access JWTs (15 min) + opaque rotating refresh tokens (hashed SHA-256 in PostgreSQL; reuse invalidates the token family).
2. **Authorization (ABAC):** Every endpoint and WebSocket channel checks `CoupleAuthorizationService.requireActiveMember(userId, coupleId)`. Knowing or guessing a UUID never grants access.
3. **Transport & Storage:** HTTPS/TLS 1.2+ mandatory (`cleartextTrafficPermitted="false"` in release Android config). Data at rest encrypted via managed PostgreSQL & S3 SSE encryption.
4. **No Client-Side E2EE (Owner Decision #2):** Standard TLS + Encryption-at-Rest was selected over client-side E2EE so users keep seamless history restore across reinstalls, server-validated media thumbnails, and push preview controls. Documented in `DECISIONS.md`.
5. **Private Media Access:** Object storage buckets are private (zero public ACLs). Upload/download uses short-lived presigned URLs (5–15 min TTL). Server validates magic bytes + MIME type + max 200 MB limit before marking media `READY`.
6. **EXIF Privacy:** Client strips GPS/location EXIF tags from shared photos before upload.
7. **Invite Security:** Invite tokens are cryptographically random, single-use, time-limited (24h), revocable, and stored only as SHA-256 hashes.
8. **Secrets Hygiene:** Zero secrets, private keys, or static TURN credentials in the Android APK or Git. Backend uses environment variables / managed secrets.
9. **PII-Free Logging:** `SafeLogger` redacts Bearer tokens, JWTs, presigned S3 query credentials, and emails before logging; R8 release config strips `Log.v/d/i`.
10. **Abuse, Unlink & Deletion:** Sliding-window rate limiting on auth, invite redemption, messaging, calling, and 200 MB upload intents; HTTP security headers (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Cache-Control: no-store`); explicit partner unlink flow and full `DELETE /users/me` data purge workflow.
