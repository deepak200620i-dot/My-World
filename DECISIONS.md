# Decisions & Architecture Decision Records (ADRs) — My World

## A. Owner-Confirmed Product Decisions

| ID | Topic | Decision | Notes / Edge-Case Rules |
| :--- | :--- | :--- | :--- |
| **PD-01** | App Name & Package | **My World** (`com.myworld.app`) | Temporary working name retired. |
| **PD-02** | Authentication | **Google Sign-In** | Credential Manager on Android + server-side Google ID token verification. |
| **PD-03** | Encryption Scope | **Standard TLS + Encryption-at-Rest** | No client-side E2EE in v1.0; enables reliable history restore, thumbnails, and optional previews. |
| **PD-04** | Nicknames | **Shared nicknames** | Synchronized across the couple space with optimistic `version` concurrency. |
| **PD-05** | Release Scope | **All Blueprint features in v1.0** | Built & verified sequentially via M0 -> M9 vertical slices without compromising durability/security. |
| **PD-06** | Minimum Android Version | **`minSdk = 29` (Android 10)**, `targetSdk = 36` (Android 16) | Play Store 2026 policy compliant. |
| **PD-07** | Media Size & Quota | **200 MB max file**, no hard couple quota initially | Requires S3 multipart presigned uploads + upload rate limits + billing alerts. |
| **PD-08** | Delete for Everyone | **Enabled; max 10 min after seen** (`read_at`) | Fallback when recipient disables read receipts: `delivered_at + 10 min`; unlimited while unread. |

## B. Pending Reversible Defaults (Awaiting Owner Override if Needed)
- **PD-09 (Love Clock Semantics):** Support both date-only (default `00:00` in creator's chosen timezone stored as UTC + `relationship_date_mode`) and optional exact timestamp.
- **PD-10 (Hosting Region & Budget):** Local Docker Compose for M0–M3; finalize cloud region/provider before M5/M9.
- **PD-11 (Stickers & GIFs):** First-party curated sticker pack first; select licensed GIF API provider before M4B.

---

## C. Architecture Decision Records (ADRs)

- **ADR-01 (Android UI/State):** Kotlin + Jetpack Compose + MVVM/UDF + Hilt + Room + Paging 3 + WorkManager. Native chosen over cross-platform for lower RAM footprint on 2–3 GB devices and direct `CallStyle`/PiP/WebRTC control.
- **ADR-02 (Backend Style):** Spring Boot 3.4 (Kotlin, Java 21) **modular monolith** rather than microservices to guarantee ACID transactions across couple membership, monotonic message sequences, and receipts.
- **ADR-03 (Database):** PostgreSQL 16 with Flyway migrations; partial unique indexes enforce single-active-couple invariant and idempotent `client_message_id`.
- **ADR-04 (Messaging Sync):** Hybrid REST (durable writes, cursor reconciliation, history pagination) + Foreground WebSocket/STOMP (live events). No permanent background sockets.
- **ADR-05 (Notifications):** FCM wake-up/alerts + WorkManager deferrable work + Android `ForegroundService` (`phoneCall`/`microphone`/`camera`) solely for active calls.
- **ADR-06 (Media):** Private S3-compatible storage + presigned multipart PUT/GET URLs so zero media bytes buffer in backend JVM heap.
- **ADR-07 (Calling):** Evaluate native WebRTC + managed TURN (e.g., Cloudflare/Metered) vs. LiveKit in M0/M5 spike before locking vendor.
