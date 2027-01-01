# Changelog — RYSAL (ريسال)

## [2.2.0] — versionCode `3` (2026-12-30)
### Engineering & Security Audit Fixes
- **Fixed hardcoded version code:** `MainActivity.kt` now passes `BuildConfig.VERSION_CODE.toLong()` (`3`) instead of hardcoded `1L` to `RysalSessionViewModel`, so onboarding profiles, device sessions, and the Updates dialog report the true build.
- **Fixed in-chat call permissions:** Calls started from inside `ChatRoomScreen` now pass through Android runtime microphone/camera permission checks (`runWithCallPermissions`) with clean audio-only fallback when camera access is denied.
- **Fixed WebRTC stats polling leak:** `RysalCallManager.dispose()` now cancels `statsPollingJob` and rejects blank incoming SDP `OFFER` packets.
- **Fresh presence on dispose:** `MainActivity` now uses `rememberUpdatedState(me)` so disconnecting broadcasts offline using the latest privacy settings.
- **Encrypted backup hardening:** `EncryptedBackupManager.decryptBackup()` now strictly validates `salt` (16 bytes), `iv` (12 bytes), PBKDF2 iteration range (`10,000..500,000`), and ciphertext length, and clears temporary key bytes after constructing `SecretKeySpec`.
- **Attachment & cache safety:**
  - `SecurityGuard.analyzeFileName()` detects and flags Unicode bidirectional/RTL override spoofing characters (e.g., `invoice\u202Efdp.apk`).
  - `GroupAntiSpamEngine` now prunes expired buckets and caps tracked groups (max 64) to bound memory usage.
  - `VoiceNoteManager.togglePlay()` sanitizes `messageId` and verifies the canonical path stays inside `cacheDir/voice_notes`.
  - `MediaHelper.readFileInfo()` sanitizes `DISPLAY_NAME` (removes path separators, bidi overrides, and control chars) and bounds Base64 bitmap decoding size.
- **Safe release update links:** `SettingsScreen` validates `https://` scheme + non-blank host, catches missing-browser errors gracefully, and displays `versionName` + `versionCode`.
- **Backup rules alignment:** Replaced sample TODO comments in `backup_rules.xml` and `data_extraction_rules.xml` with explicit exclude-all rules matching `android:allowBackup="false"`.
- **Metadata sync:** Updated `metadata.json` description to reflect RYSAL's green/white/dark design (name and capabilities unchanged).
- **Repository & CI hygiene:** Hardened `.gitignore` (excludes all keystores, `.env`, `.apk`, `.zip`, temp logs), added GitHub Actions APK build workflow (`.github/workflows/build-apk.yml`), and added this `CHANGELOG.md`.

### Phase 3 — Media, Stories, Files & Voice Hardening
- **Media & EXIF Prep:** Added EXIF orientation auto-rotation (`ExifInterface`), subsampled bitmap decoding, and strict attachment/video validation (`MediaValidation`, `MediaDeviceHelper`).
- **In-app Video & Safe Local File Caching:** Added `VideoPlayerDialog` with seek/mute/error states and `FileProvider` canonical confinement (`cacheDir/media_cache`, `cacheDir/voice_notes`) with zero broad storage permissions.
- **Voice Note Hardening:** Single active playback enforcement, playback speed steps (`0.5x–3.0x`), seek support, minimum duration / corrupt-file guards, and guaranteed `MediaRecorder`/`MediaPlayer` cleanup on lifecycle leave.
- **Stories 24h & Privacy:** Enforced exact audience allowlist + `hiddenFromUids` isolation, archive toggle, viewer tracking, and honest Storage limitations for non-inline binaries.

### Phase 4 — RYSAL Touch, Eye-Comfort & Quiet Messaging
- **Eye-Comfort Theme Refinement:** Soft sage-emerald light palette (`MistCanvas`, `SoftEmeraldAccent`) and deep muted dark palette (`ObsidianSlateBg`, `DeepJadeSurface`) for prolonged reading comfort.
- **RYSAL Touch Features:** Message of the Day (`motdText`/`motdAuthor*`) per conversation, per-user synced chat wallpapers & bubble presets (`users/{uid}/chat_prefs/{conversationId}`), synced last-read unread divider, Room + AlarmManager message reminders (`RysalDatabase` v4 with `MIGRATION_3_4`), advanced in-chat search filters, quiet reading & reduce-motion accessibility toggles, and notification timing controls.

### Phase 5 — Final Comprehensive Audit & Production Readiness
- **Code-to-Rules Parity & Blueprint Sync:** Audited all 12 security domains across Kotlin repositories, UI lifecycles, `firestore.rules`, and updated `firebase-blueprint.json` with Phase 2–4 schemas.
- **Visual & Build Updates (Carried from v2.2.0 baseline):**
  - Completed emerald green, white, and dark-mode redesign (removed remaining gold/amber hexes and dark black launch theme).
  - Regenerated emerald `img_owner_banner.jpg` and adaptive launcher icons across all 5 mipmap densities.
  - Fixed clipped KPI pills on `OwnerAdminDashboardScreen` and bound hero badge dynamically to `BuildConfig.VERSION_NAME`.
  - Enabled ABI splits (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` + universal APK) and legacy native lib packaging for smaller downloads.

## [2.1.0] — versionCode `2`
- Phase 2 messaging, reactions, disappearing messages, edit history, polls, topics, anti-spam, encrypted local backups, WebRTC ICE restart & diagnostics.
- Verified sole-OWNER lock (`magdyelhaag2@gmail.com`) and closed registration by default.

## [1.0.0] — versionCode `1`
- Initial RYSAL messaging prototype (deprecated black/gold theme; do not install old `RYSAL_Delivery_Package.zip`).
