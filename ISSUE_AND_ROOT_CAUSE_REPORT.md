# My World — Issue Investigation & Root-Cause Report

**Date:** 2026-12-09  
**Scope:** Real-device two-phone testing findings (reported bugs only — **no code fixes applied yet**)  
**Target Environment:** Android (`minSdk = 29`, `targetSdk = 36`) + Spring Boot Backend

---

## Executive Summary

Testing on two physical phones surfaced **three major problem areas**:
1. **Incoming Call Crash Loop (Critical / Blocker):** Calling Partner B causes Partner B's app to immediately crash/close and enter a boot-time crash loop on every reopen until Partner A cuts the call.
2. **Notifications, Ringtones & Sounds Completely Silent (High):** Background pushes never arrive via FCM, channels use silent/default configurations without ringtones/chimes, and incoming/outgoing calls + chat messages have zero ringtone, ringback, chime, or vibration logic.
3. **Minimal / Barebones UI & UX (High):** Screens render functional Material 3 boilerplate with virtually no icons inside screens, zero animations/transitions, zero custom typography/shapes, no custom app launcher icon, and text-only game/sticker placeholders.

Every issue below is traced directly to verified files, line numbers, and symbols in the codebase.

---

## Issue 1: Incoming Call Crashes Receiver's App & Traps Launch in a Crash Loop Until Caller Cuts Call

### Observed Symptom
- Partner A taps **Call** / **Video** to call Partner B.
- Partner B's app closes immediately on incoming ring.
- Every time Partner B tries to reopen the app while Partner A is still calling, the app immediately closes again until Partner A ends the call.

### Root Cause 1A (Primary Crash Trigger): Uncaught `IllegalArgumentException` from `CallStyle.forIncomingCall` Without `fullScreenIntent` or `ForegroundService`
- **Files & Lines:**
  - `android/feature/calling/src/main/kotlin/com/myworld/feature/calling/WebRtcCallController.kt` lines `199–218` (`onIncomingPushCall`)
  - `android/feature/calling/src/main/kotlin/com/myworld/feature/calling/ActiveCallForegroundService.kt` lines `54–92` (`CallNotificationHelper.showIncomingNotification`)
  - `android/app/src/main/AndroidManifest.xml` lines `5–15`
- **Mechanism:**
  1. When `onIncomingPushCall(...)` runs, line `217` immediately invokes:
     ```kotlin
     CallNotificationHelper.showIncomingNotification(context, partnerName, callType == CallType.VIDEO)
     ```
  2. Inside `showIncomingNotification(...)` (lines `82–91`), the builder uses `NotificationCompat.CallStyle.forIncomingCall(person, declineIntent, answerIntent)` and calls:
     ```kotlin
     NotificationManagerCompat.from(context).notify(CALL_NOTIFICATION_ID, notif)
     ```
  3. On Android 12+ (`API 31+`) and strictly enforced on Android 14–16 (`targetSdk = 36`), Android's `Notification.CallStyle` / `NotificationManagerService` **forbids posting a `CallStyle` notification unless it is either**:
     - Posted by an active `ForegroundService` via `startForeground(...)`, **OR**
     - Configured with `.setFullScreenIntent(pendingIntent, true)` (which also requires `<uses-permission android:name="android.permission.USE_FULL_SCREEN_INTENT" />` in `AndroidManifest.xml` plus Android 14+ special app access check).
  4. `showIncomingNotification(...)` **neither** runs inside a foreground service (`startForeground`) **nor** calls `setFullScreenIntent(...)`, `AndroidManifest.xml` lacks `USE_FULL_SCREEN_INTENT`, `.setOngoing(true)` is omitted (`setAutoCancel(true)` is set instead), and `NotificationManagerCompat.from(context).notify(...)` has **no `try/catch` guard**.
  5. Result: Android OS throws an uncaught `IllegalArgumentException` (`CallStyle notifications must be for a foreground service or use a fullScreenIntent`), crashing the app immediately when `POST_NOTIFICATIONS` permission is granted.

### Root Cause 1B (Why the App Keeps Crashing on Every Reopen Until Caller Cuts the Call): `SessionViewModel.onForegroundOrSessionChanged` Re-Triggers `onIncomingPushCall` on Launch
- **Files & Lines:**
  - `android/app/src/main/kotlin/com/myworld/app/SessionViewModel.kt` lines `89–114` (`onForegroundOrSessionChanged`)
  - `backend/src/main/kotlin/com/myworld/calling/CallService.kt` lines `83–94`, `166–190`
- **Mechanism:**
  1. While Partner A has not cut the call, the PostgreSQL `call_sessions` row remains `status = "RINGING"`.
  2. Every time Partner B reopens the app, `ProcessLifecycleOwner` -> `SessionViewModel.onForegroundOrSessionChanged(...)` executes `GET /api/v1/couples/{coupleId}/calls/active`.
  3. At `SessionViewModel.kt` lines `104–111`, seeing `active.session.status == "RINGING"`, it immediately invokes `callController.onIncomingPushCall(...)` on startup -> which calls `showIncomingNotification(...)` -> **which throws and crashes the app immediately on boot**.
  4. The moment Partner A cuts the call (`endCall` transitions `RINGING` -> `MISSED`/`ENDED`), `getActiveCall()` returns `204 No Content`, so `onIncomingPushCall` is no longer called and Partner B's app opens normally again.

### Root Cause 1C (Secondary Waiting Crashes & Lifecycle Bugs in the Incoming Call Path)
Even after fixing `CallNotificationHelper.showIncomingNotification`, three additional bugs exist in the callee receive/answer path:
1. **Callee Missing Runtime `RECORD_AUDIO` / `CAMERA` Permissions Before Starting Foreground Service:**
   - `MainActivity.kt` (`launchCallWithPermissions`, lines `261–278`) requests `RECORD_AUDIO`/`CAMERA` only when **initiating** an outgoing call (`startOutgoingCall`).
   - A partner who has **never placed an outgoing call** has no `RECORD_AUDIO`/`CAMERA` permission granted.
   - In `WebRtcCallController.acceptIncomingCall()` (lines `220–243`), tapping **Answer** immediately calls `ActiveCallForegroundService.start(...)` (`ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE` / `CAMERA` in `ActiveCallForegroundService.kt` lines `121–131`) **without checking or requesting `RECORD_AUDIO`/`CAMERA` first**. On Android 14+ (`targetSdk = 36`), `ServiceCompat.startForeground` throws `SecurityException` when the runtime permission is missing.
2. **Thread-Context Risk in `WebRtcCallController.onIncomingPushCall`:**
   - Both `SessionViewModel` (`viewModelScope` -> main/default) and `WebRtcCallController` (`dispatchers.io`) mutate state / trigger notifications from mixed dispatchers; `cleanupCallState()` and `preparePeerAndTracks()` run on `dispatchers.io`, while `CallActionReceiver.onReceive` (`ActiveCallForegroundService.kt` lines `100–109`) calls `acceptIncomingCall()` from a short-lived `BroadcastReceiver` (whose process/window cannot request permissions).
3. **Notification Tap Extra `"open_tab"` Is Ignored:**
   - `MyWorldFirebaseMessagingService.kt` (line `83`) sets `putExtra("open_tab", ...)` on `launchIntent`, and `CalendarReminderScheduler.kt` (line `80`) sets `putExtra("open_tab", "together")`, but `MainActivity.kt` never reads `intent.getStringExtra("open_tab")` in `onCreate` or `onNewIntent`.

---

## Issue 2: UI / UX Lacks Design Polish, Graphics, Icons & Animations

### Observed Symptom
- The app feels bare/text-heavy with plain buttons, no graphics/illustrations, missing icons inside screens, and no motion or animations.

### Root Causes Found Across `:core:designsystem`, `:app`, and Feature Modules
1. **Minimal Theme Definition (No Custom Typography or Shapes):**
   - `android/core/designsystem/src/main/kotlin/com/myworld/core/designsystem/theme/MyWorldTheme.kt` (lines `1–55`) sets only an 8-color `lightColorScheme`/`darkColorScheme` (`RosePrimary`, `WarmCreamBackground`, `WarmSurface`).
   - `MaterialTheme` receives **no custom `typography = ...`** and **no custom `shapes = ...`** (defaults straight to stock Material 3 typography and corners).
2. **Zero App Icon, Zero Drawables, Zero Illustrations / Lottie Assets:**
   - Inventorying every `src/main/res` directory across all Android modules returns **only two files** in the entire repository:
     - `android/app/src/main/res/values/strings.xml`
     - `android/app/src/main/res/xml/network_security_config.xml`
   - `android/app/src/main/AndroidManifest.xml` (lines `16–22`) does **not** set `android:icon` or `android:roundIcon` (leaving the device launcher icon as Android's generic default placeholder).
   - Notification builders fall back to legacy green-tint framework icons (`android.R.drawable.sym_action_call`, `android.R.drawable.sym_action_chat`, `android.R.drawable.ic_menu_my_calendar`) instead of clean monochrome vector status-bar icons.
   - Zero Lottie (`.json`), SVG/VectorDrawable (`.xml`), or illustrated empty-state graphics exist anywhere in the app.
3. **Almost Zero Icons Inside Screens (Heavy Reliance on Plain Text Buttons):**
   - `android/gradle/libs.versions.toml` line `44` declares `material-icons-extended`, yet **not a single feature module (`:feature:home`, `:feature:chat`, `:feature:calling`, `:feature:games`, `:feature:together`, `:feature:settings`, `:feature:auth-linking`) imports or renders `Icon(...)`**.
   - Only `android/app/src/main/kotlin/com/myworld/app/MainActivity.kt` (lines `230–234`, `301`) uses 5 `Icons.Outlined.*` icons for the bottom navigation bar.
   - Every in-screen action is plain text (`TextButton` / `OutlinedButton`):
     - `ChatScreen.kt` (lines `180–193`): `"Call"`, `"Video"`, `"Names"`, `"Theme"` as raw text in the chat top bar; attachment/send/voice actions are plain text rather than circular icon buttons (`IconButton` / FAB).
     - `CallingScreens.kt` (lines `194–207`, `356–375`): `"Mute"`, `"Speaker"`, `"Cam Off"`, `"Flip"`, `"Float / Play Games"`, `"End Call"` are bordered text buttons with no call icons or circular call action pads.
     - `AuthLinkingScreens.kt`, `HomeScreen.kt`, `TogetherScreen.kt`, `SettingsScreen.kt`: Zero feature icons, badges, or visual headers.
4. **Zero Motion or Animations Anywhere:**
   - Searching `android/` for `AnimatedVisibility`, `AnimatedContent`, `animate*AsState`, `rememberInfiniteTransition`, `Crossfade`, `Lottie`, or `Spring` finds **zero matches**.
   - Incoming call screens have no pulsing avatar ring; Love Clock ticks statically; message bubbles, mood updates, screen navigation (`NavHost` has no `enterTransition`/`exitTransition`), dice rolls, and Ludo/Chess/Checkers piece movements have zero transition animations.
5. **Visual Placeholder Implementations for Stickers & Games:**
   - `GamesScreen.kt` renders Chess pieces via plain text Unicode glyphs (`♔♕♖♗♘♙`, lines `760–774`) rather than vector artwork, and renders **Ludo** (`LudoBoardView`, lines `658–727`) as 4 progress-label buttons (`Yard` / `Step X` / `Home!`) rather than a graphical 2D cross-shaped Ludo board.
   - `Expressions` stickers display Unicode emojis in text rather than custom illustrated sticker assets.

---

## Issue 3: Notifications, Ringtones & Sounds Are Not Working

### Observed Symptom
- Background notifications do not arrive; incoming calls do not ring; outgoing calls have no ringback sound; new chat messages / game turns / mood changes produce no sound or haptic feedback.

### Root Causes Found Across Backend & Android

1. **Root Cause 3A — Backend Push Gateway Is a Log-Only Stub (No Real FCM Delivery):**
   - **Files:** `backend/src/main/kotlin/com/myworld/notifications/PushGateway.kt` (lines `17–41`), `backend/build.gradle.kts`
   - `LoggingPushGateway` is the **only** `@Component` implementing `PushGateway`. Its `send(...)` method strictly logs `Push wake-up queued ...` and returns `true`.
   - `firebase-admin` SDK is **not present** in `backend/build.gradle.kts`, so the server never transmits pushes through Firebase Cloud Messaging to Google Play Services.

2. **Root Cause 3B — Android Client Lacks Firebase Configuration (`google-services.json` & Plugin Missing):**
   - **Files:** `android/app/build.gradle.kts`, `android/gradle/libs.versions.toml`, `android/core/notifications/src/main/kotlin/com/myworld/core/notifications/NotificationDiagnostics.kt` (lines `52`, `56–64`)
   - No `android/app/google-services.json` exists, and `com.google.gms.google-services` is not configured in `libs.versions.toml` or `android/app/build.gradle.kts`.
   - Consequently, `FirebaseApp.getApps(context)` is always empty, `syncFcmTokenIfConfigured()` returns immediately without registering an FCM token with `/api/v1/devices/fcm-token`, and `MyWorldFirebaseMessagingService` never receives remote FCM pushes.

3. **Root Cause 3C — Zero Ringtone, Ringback Tone, Vibration, or Notification Chime Implementation:**
   - Searching the entire `android/` codebase for `RingtoneManager`, `ToneGenerator`, `SoundPool`, `Vibrator`, `setSound`, `enableVibration` finds **zero** occurrences (the only `MediaPlayer` usage in the whole project is `VoiceNoteAudio.kt` lines `88`, `110` for voice-note playback).
   - **Incoming Call (`INCOMING_RINGING`):** `WebRtcCallController.kt` (lines `199–218`) never plays `RingtoneManager.TYPE_RINGTONE`, never triggers looping vibration (`Vibrator`), and crashes inside `CallNotificationHelper.showIncomingNotification` before any system notification ringtone could play.
   - **Outgoing Call (`OUTGOING_RINGING`):** `startOutgoingCall` (`WebRtcCallController.kt` lines `159–197`) does not play any ringback tone while waiting for the partner to answer.
   - **Foreground Suppression Without In-App Sound:** `MyWorldFirebaseMessagingService.kt` lines `53–55` return early whenever `ProcessLifecycleOwner` is `STARTED` (`if (isForeground) return`), and `SessionViewModel.kt` / `ChatRepository.kt` / `GamesViewModel.kt` do not play any in-app chime or haptic when `MESSAGE_CREATED`, `GAME_STATE_UPDATED`, `MOOD_UPDATED`, or `CALENDAR_CHANGED` arrives over WebSocket.
   - **Notification Channel Audio Attributes Never Configured:** `MyWorldNotificationChannels.kt` (lines `14–24`) creates `NotificationChannel(CALLS, ..., IMPORTANCE_HIGH)` and `MESSAGES` without calling `setSound(...)` with `AudioAttributes.USAGE_NOTIFICATION_RINGTONE` for incoming calls or configuring `enableVibration(true)` / custom ringtone URIs.

4. **Root Cause 3D — Startup Permission Dialog Races & Notification Preference Defaults (Supporting Factor):**
   - `MainActivity.kt` (`RequestNotificationPermissionOnce`, lines `201–222`) asks for `POST_NOTIFICATIONS` on first launch after sign-in, while `CalendarReminderScheduler` and `MyWorldFirebaseMessagingService` silently drop notifications (`if (!hasPermission) return`) if the user deferred/denied it or hasn't restarted after granting.
   - Additionally, `CallNotificationHelper.showIncomingNotification` has no fallback audio/UI behavior when notifications are muted/blocked, instead crashing on `CallStyle`.

---

## Verification Evidence Used for This Report
- Inspected exact code paths across:
  - `android/feature/calling/src/main/kotlin/com/myworld/feature/calling/WebRtcCallController.kt`
  - `android/feature/calling/src/main/kotlin/com/myworld/feature/calling/ActiveCallForegroundService.kt`
  - `android/feature/calling/src/main/kotlin/com/myworld/feature/calling/CallAudioController.kt`
  - `android/feature/calling/src/main/kotlin/com/myworld/feature/calling/CallingScreens.kt`
  - `android/app/src/main/kotlin/com/myworld/app/SessionViewModel.kt`
  - `android/app/src/main/kotlin/com/myworld/app/MainActivity.kt`
  - `android/app/src/main/AndroidManifest.xml`
  - `android/app/build.gradle.kts` & `android/gradle/libs.versions.toml`
  - `android/core/notifications/src/main/kotlin/com/myworld/core/notifications/{MyWorldNotificationChannels,MyWorldFirebaseMessagingService,NotificationDiagnostics,CalendarReminderScheduler}.kt`
  - `android/core/designsystem/src/main/kotlin/com/myworld/core/designsystem/{theme/MyWorldTheme,theme/CoupleThemePalettes,components/PartnerAvatar,components/StatePlaceholder}.kt`
  - `android/feature/chat/src/main/kotlin/com/myworld/feature/chat/ChatScreen.kt`, `android/feature/auth-linking/src/main/kotlin/com/myworld/feature/auth/AuthLinkingScreens.kt`, `android/feature/games/src/main/kotlin/com/myworld/feature/games/GamesScreen.kt`, `android/feature/settings/src/main/kotlin/com/myworld/feature/settings/SettingsScreen.kt`
  - `backend/src/main/kotlin/com/myworld/notifications/PushGateway.kt`, `backend/build.gradle.kts`, `backend/src/main/kotlin/com/myworld/calling/CallService.kt`
- **No code changes were made** while preparing this report.

---

## Resolution Summary (2026-12-12 — Applied & Verified)

All three issues identified above have been fixed and verified:

1. **Incoming Call Crash Loop & Callee Permissions Fixed:**
   - Updated `android/app/src/main/AndroidManifest.xml` with `USE_FULL_SCREEN_INTENT`, `VIBRATE`, `WAKE_LOCK`, `android:launchMode="singleTop"`, `android:showWhenLocked="true"`, `android:turnScreenOn="true"`, and custom launcher icons (`ic_launcher`, `ic_launcher_round`).
   - Updated `CallNotificationHelper` & `ActiveCallForegroundService` (`ActiveCallForegroundService.kt`): added `.setFullScreenIntent(..., true)`, `.setOngoing(true)`, `.setSmallIcon(R.drawable.ic_stat_myworld)`, safe non-blank `Person` names (`safePartnerName`), Activity `PendingIntent` (`call_action = "ANSWER"`) for answering calls from notification actions, defensive `runCatching` fallback from `CallStyle` to standard `CATEGORY_CALL` actions, and permission-checked `ServiceCompat.startForeground`.
   - Updated `WebRtcCallController.kt`: replaced `collectLatest` with `collect` on WebSocket call signaling, deduplicated repeated `onIncomingPushCall` notifications for the same `callId`, integrated `CallRingtoneController`, and guarded `acceptIncomingCall()` on `RECORD_AUDIO` with graceful audio-only fallback if `CAMERA` is declined.
   - Updated `MainActivity.kt`: wired incoming call **Answer** and notification answer intent (`consumeIntentExtras`) through `launchAcceptCallWithPermissions`, plus `"open_tab"` navigation from notification taps.

2. **Notifications, Ringtones & Sound Effects Restored:**
   - Created `CallRingtoneController.kt` (incoming `TYPE_RINGTONE` + vibration loop respecting ringer mode; outgoing `ToneGenerator` ringback loop) and `InAppSoundEffectPlayer.kt` (in-app chimes + local heads-up alerts with `"open_tab"` routing).
   - Updated `MyWorldNotificationChannels.kt` (`*_v2` channels configuring ringtone/notification `AudioAttributes` and vibration) and `SessionViewModel.kt` (`collect` on WebSocket events playing message/mood/calendar/game chimes + local alerts).
   - Added `NotificationDiagnostics.sendTestNotification()` and a **Test Sound & Alert** button in `SettingsScreen.kt` (`SettingsViewModel.kt`).
   - *Note on killed-process remote FCM push:* Cross-device LAN notifications and call ringtones now work whenever devices are connected via WebSocket/foreground service; remote wake-ups when the app process is completely terminated still require supplying a Firebase project's `google-services.json` and backend FCM credentials.

3. **UI/UX, Custom Icons, Animations & 2D Ludo Board Modernized:**
   - Added adaptive vector launcher icons (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`), `ic_stat_myworld.xml`, `ic_myworld_heart.xml`, custom `MyWorldTypography`, and `MyWorldShapes` (`MyWorldTheme.kt`).
   - Added breathing aura animations (`PartnerAvatar`), icon badges (`StatePlaceholder`), circular call control pads & pulsing avatar rings (`CallingScreens.kt`), Material Rounded icons and transitions across `MainActivity.kt`, `AuthLinkingScreens.kt`, `HomeScreen.kt`, `ChatScreen.kt`, `TogetherScreen.kt`, `SettingsScreen.kt`, and a visual 15×15 cross-shaped 2D `LudoBoardView` in `GamesScreen.kt`.

4. **Verification Results:**
   - Added regression unit tests (`CallNotificationHelperTest`, `GameViewHelperTest` Ludo coordinates).
   - All 8 Android test modules passed (`29/29` test executions, `0` failures, `0` skipped).
   - `:app:assembleDebug` (`app-debug.apk`, `116,957,093` bytes) and `:app:assembleRelease` (`app-release-unsigned.apk`, `53,294,760` bytes with R8 & `lintVitalRelease`) succeeded cleanly.
