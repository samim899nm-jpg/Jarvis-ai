# Changelog

## Revision 8

### Fixed
- **False Offline Connection Errors:** Replaced naive active-network check with `AndroidConnectivityProbe` requiring both `NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED`, paired with automatic `1s, 2s, 4s` exponential backoff retries (`OnlineBackoffPolicy`) before reporting connection failure.
- **No Unwanted Key Deletion on Rejection:** When an existing stored key is rejected during chat (`INVALID_KEY`), Jarvis now keeps the user in Chat and shows a **Replace Key** banner instead of wiping the key or kicking the user back to onboarding.
- **Chat Mic vs Voice Orb Separation:** Replaced Chat mic navigation to Voice screen with a dedicated, isolated `ChatInputVoiceHelper` inside the current conversation so dictating in Chat never navigates to Voice Mode or triggers Voice Orb animations.
- **Persistent Chat History:** Fixed conversation creation and lifecycle so creating a New Chat never deletes prior chats; every message and action event is saved with full date & time metadata.
- **Android 14+ Foreground Service Safety:** Updated `JarvisVoiceForegroundService` and `JarvisFloatingOverlayService` (`microphone|specialUse`) with runtime `RECORD_AUDIO` and keyguard checks before adding `FOREGROUND_SERVICE_TYPE_MICROPHONE` to prevent `SecurityException` crashes.
- **Backup Security:** Excluded encrypted credential vault (`jarvis_secure_vault.xml`) and model cache (`jarvis_gemini_model_cache.xml`) from Android backup & device transfer rules.

### Added
- **One-Time First-Run Permission Onboarding (`PermissionOnboardingScreen`):** Sticky per-install setup before API key entry showing the 4 core permissions (Microphone, Notifications, Display Over Other Apps, Media & Chosen Files), animated green `"Allowed"` status cards (respecting Android *Remove animations*), live `ON_RESUME` status refresh, and an always-enabled **Continue** button.
- **Dedicated API Key Onboarding (`ApiKeyOnboardingScreen`) & Direct Launch to Chat:** One-time key verification screen that immediately opens directly to `ChatScreen` and skips both onboarding screens on every subsequent app launch.
- **Chat History Screen (`HistoryScreen`):** Newest-first sorted sessions with formatted date & time, search, Open, Rename, Pin, and Delete with confirmation dialog.
- **Permissions & Capabilities Screens (`PermissionsScreen`, `CapabilitiesScreen`):** Accessible from Settings to inspect live status, manage all system/runtime permissions, and enable features grouped by *Active Now* vs *Needs Setup*.
- **Auto Voice Speech Mode & Phonetic Mode (BN):** Persisted toggles (default **Off**) synced across both Chat and Voice Mode, backed by `PhoneticBanglaTransliterator` and prompt directives for Banglish -> Bangla script replies.
- **Multi-Step Accessibility Automation & Guardrails:** Sequential automation engine with cooperative **Stop Automation**, Accessibility-off partial execution + Enable CTA, protected-screen refusal (lock screen, `FLAG_SECURE`/null window, password fields, system permission/security dialogs), per-action confirmation rules in Settings, and background app-launch notification Open buttons.
- **Always Listen Foreground Service:** Continuous background `SpeechRecognizer` loop with `Stop Listening` + quick-trigger notification controls, TTS + heads-up reply alerts, actionable mic-blocked alerts, and battery optimization exemption link in Settings.

### Android OS Limits
- Apps cannot silently toggle Android runtime permissions, Overlay, Accessibility, Battery Optimization, or Notification Listener access; Jarvis opens the exact system prompt or settings page in 1 tap.
- Accessibility services cannot interact with `FLAG_SECURE`, lock screen, password/PIN fields, or Android permission controller dialogs; Jarvis stops and asks the user to complete those steps manually.
- Android may throttle background services under aggressive OEM battery savers unless the user opts into Battery Optimization Exemption.
