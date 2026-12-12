# Changelog — My World

## [1.0.1] - 2026-12-12 (Two-Device QA Fixes & UI/UX Polish)
### Fixed
- Incoming call crash loop on Android 12–16 (`CallNotificationHelper`: `setFullScreenIntent(..., true)`, `setOngoing(true)`, `safePartnerName`, safe `runCatching` fallback from `CallStyle`, Activity-launched Answer intent, runtime `RECORD_AUDIO`/`CAMERA` permission checks via `MainActivity` before `ActiveCallForegroundService.start`).
- WebSocket event dropping (`collectLatest` -> `collect` in `SessionViewModel` and `WebRtcCallController`) and ignored notification `"open_tab"` extras in `MainActivity`.

### Added
- `CallRingtoneController` for incoming device ringtone + vibration loop and outgoing ringback tone.
- `InAppSoundEffectPlayer`, `ic_stat_myworld` notification icon, audio-configured `*_v2` notification channels in `MyWorldNotificationChannels`, WebSocket message/mood/calendar/game chimes + local heads-up alerts in `SessionViewModel`, and `"Test Sound & Alert"` diagnostic trigger in Settings.
- Custom adaptive launcher icon (`ic_launcher` / `ic_launcher_round`), `MyWorldTypography`, `MyWorldShapes`, pulsing `PartnerAvatar`, circular call buttons (`CallingScreens`), Material Rounded icons & Compose transitions across all screens, and a visual 15×15 cross-shaped 2D Ludo board (`GamesScreen`).
- Regression unit tests (`CallNotificationHelperTest`, `GameViewHelperTest` Ludo coordinates); verified `29/29` Android unit tests, `:app:assembleDebug`, and `:app:assembleRelease` (`lintVitalRelease` clean).

## [1.0.0] - 2026-12-08 (M9 Release Prep & Hardening)
### Added
- Backend production hardening: `SecurityConfig` HTTP security headers (`nosniff`, `DENY`, `no-referrer`, `no-store`), `application-prod.yml`, non-root multi-stage `backend/Dockerfile`, and `SecurityHardeningTest`.
- Android hardening & Play Store readiness: PII/secret-redacting `SafeLogger` + `SafeLoggerTest`, low-RAM adaptive `BoundedImageLoaderFactory`, full R8/ProGuard `proguard-rules.pro`, `:core:notifications` transitive `api(libs.firebase.messaging)` fix for `lintVitalRelease`, `versionCode = 10`, `versionName = "1.0.0"`, `minSdk = 29`, `targetSdk = 36`.
- Verified R8 release APK (`app-release-unsigned.apk`, `53,225,780` bytes) with zero release lint errors.

## [0.9.0-m8] - 2026-12-08
### Added
- `:core:model` `CallDisplayMode` (`FULL_SCREEN`, `IN_APP_FLOATING`, `SYSTEM_PIP`) & `CallPipPolicy` (`CallPipPolicyTest`).
- `WebRtcCallController`: display-mode switching, safe video sink swapping, low-memory (`onTrimMemory`) & camera-error graceful audio-only fallback.
- `:feature:calling`: draggable `InAppFloatingCallBubble`, fullscreen `Float / Play Games` minimize control, and `SystemPipCallContent`.
- `:feature:games` `InGameCommunicationBar` for continuous Voice & Video calling during live board games without dropping across tab transitions.
- `:app` `AndroidManifest.xml` `supportsPictureInPicture="true"` + `configChanges` and `MainActivity` PiP lifecycle (`onUserLeaveHint`, `onPictureInPictureModeChanged`, `onTrimMemory`).

## [0.8.0-m7] - 2026-12-08
### Added
- Backend `games` module (`ChessEngine`, `CheckersEngine`, `SnakesLaddersEngine`, `LudoEngine`, `GameService`, `GameController`, `GameWebSocketController`, `NotificationService.notifyGameTurn`, Flyway `V8`) with pessimistic row locking, `expectedStateVersion` conflict guards, `moveIdempotencyKey` deduplication, server-rolled dice, and `GAME_STATE_UPDATED` STOMP broadcasts.
- Android `:core:model` (`GameType`, `GameSession`, `GameBoardSnapshot`), Room v6 (`MIGRATION_5_6` `cached_game_sessions`), `:core:network` `GameRepository` + WS `GameStateUpdated`, `:core:notifications` `GAME_TURN` routing, `:feature:games` Lobby + interactive boards for Ludo, Chess, Snakes & Ladders, and Checkers with reconnect sync & forfeit confirmation.

## [0.7.0-m6] - 2026-12-08
### Added
- Backend `calendar` (`CalendarService`, `VirtualDateService`, `CalendarAndDatesController`, `NotificationService.notifyCalendarUpdate`, Flyway `V7`) with timezone-safe `allDay`/`localDate`, leap-year-safe `ANNUAL`/`MONTHLY` recurrence, `expectedVersion` optimistic concurrency, interactive activity bank, and STOMP `CALENDAR_CHANGED`/`VIRTUAL_DATE_CHANGED` broadcasts.
- Android `:core:model` (`CalendarEvent`, `VirtualDate`, `CalendarOccurrenceHelper`), Room v5 (`MIGRATION_4_5`), `:core:network` `TogetherRepository` + `CalendarReminderPort`, `:core:notifications` `WorkManagerCalendarReminderScheduler` respecting `CALENDAR` category & quiet-hours preferences, `:feature:home` `UpcomingTogetherCard`, and `:feature:together` Love Calendar + Virtual Dates + Date Log + explicit user-confirmed call triggers.

## [0.6.0-m5] - 2026-12-08
### Added
- Backend `calling` (`TurnCredentialService`, `CallService`, `CallController`, STOMP `/app/couples.{coupleId}.call.signal`, high-priority `CALL_RING` FCM, Flyway `V6`).
- Android `:feature:calling` (`WebRtcCallController` with `io.github.webrtc-sdk:android:150.7871.09`, lazy init, audio-only fallback, network handover ICE restart; `CallAudioController`; `ActiveCallForegroundService` + `NotificationCompat.CallStyle`; `ActiveCallOverlay` and Chat Call/Video triggers).

## [0.5.0-m4] - 2026-12-07
### Added
- Backend `media` (S3/MinIO single & 10 MB-chunk multipart presigned uploads up to 200 MB, `MagicByteValidator`, short-lived signed download URLs, S3 object deletion on message delete-for-everyone, Flyway `V5`), `expressions` (curated 8-category sticker catalog, favorites, gated GIF search), and media/sticker message support.
- Android Room v4 (`MIGRATION_3_4`), EXIF-stripped `ImageCompressor`, `VoiceNoteRecorder`/`VoiceNotePlayer`, streaming 8 KB-buffer `StreamingMediaUploader`, Chat attachment tray, voice recording bar, inline media/voice/sticker bubbles, and Sticker/GIF picker.

## [0.4.0-m3] - 2026-12-06
### Added
- Backend `messaging`, `realtime` (STOMP `/ws` with JWT & couple-topic authorization), `notifications` (FCM token lifecycle, category preferences, quiet hours), privacy toggles (`PATCH /users/me/privacy`), and Flyway `V4`.
- Android Room v3 (`MIGRATION_2_3`), Paging 3 `ChatRepository` with durable `PENDING` outbox, `MessageOutboxWorker` & `SyncMessagesWorker`, foreground-only `ChatWebSocketClient` with jittered backoff, `MyWorldFirebaseMessagingService`, `NotificationDiagnostics`, full Chat timeline UI, and Settings privacy/notification/diagnostics controls.

## [0.3.0-m2] - 2026-12-06
### Added
- Backend `couple` shared settings synchronization (`PATCH /api/v1/couples/{id}/settings` with `expectedVersion` optimistic concurrency, Flyway `V3`) and `mood` module (`PUT/GET/DELETE /api/v1/couples/{id}/mood` with 9 presets and server-computed expiry).
- Android Room DB v2 (`MIGRATION_1_2`) with offline-first `CachedCoupleEntity` and `CachedMoodEntity`, `MoodRepository`, and `SessionRepository.updateCoupleSettings`.
- 6 Love Clock visual themes & 5 Shared Chat themes (`CoupleThemePalettes`), `PartnerAvatar` with initials fallback, visibility-scoped 1s Love Clock ticker, Love Clock & Mood editor dialogs, and synchronized Chat theme & nickname controls.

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
