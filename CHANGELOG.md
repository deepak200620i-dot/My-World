# Changelog — My World

## [0.2.0-m1] - 2026-12-06
### Added
- Backend `identity` & `couple` modules: Google ID token verifier, HS256 JWT + rotating refresh tokens with reuse family revocation (`V2` Flyway migration), rate limiting, `/users/me` profile & account deletion, atomic `CoupleSpace` creation, SHA-256 single-use `MW-XXXX-XXXX` invite codes, `CoupleAuthorizationService`, and couple unlinking.
- Android `:core:network` AES-256-GCM Keystore `TokenStore`, `AuthHeaderInterceptor`, `TokenRefreshAuthenticator`, `MyWorldApiClient`, and `SessionRepository`.
- Android `:feature:auth-linking` (Credential Manager Google Sign-In + Couple Space Create/Invite/Join), `:feature:settings` (Profile edit, Unlink & Delete Account dialogs), and `:app` session routing gate.

## [0.1.0-m0] - 2026-12-06
### Added
- Completed Milestone 0 discovery, architecture analysis, and ADR baseline.
- Created `progress.md` and full living documentation suite (`README.md`, `PROJECT_STATUS.md`, `ARCHITECTURE.md`, `DATABASE_SCHEMA.md`, `API_DOCUMENTATION.md`, `WEBSOCKET_EVENTS.md`, `SECURITY.md`, `TESTING.md`, `DEPLOYMENT.md`, `DECISIONS.md`, `CHANGELOG.md`).
- Scaffolded local Docker infrastructure (`infra/`), Spring Boot modular monolith (`backend/`), and multi-module Jetpack Compose Android project (`android/`).
