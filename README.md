# Jarvis AI Assistant (Android)

**Jarvis** is an Android AI assistant built in Kotlin and Jetpack Compose (`minSdk 26`, `targetSdk 36`). It connects directly to Google Gemini using **only a Google Gemini API key** — with no manual model selection, no hardcoded legacy models, isolated Chat vs Voice mics, Phonetic Banglish-to-Bangla support, persistent Chat History, Always Listen background voice service, and safe Accessibility automation.

---

## First-Run Setup Guide

### 1. First-Run Permissions (One-Time)
On initial launch after installing Jarvis, a dedicated Permission Onboarding screen appears **once** before API key setup with the 4 core permissions:
1. **Microphone** — Voice input in Chat and Voice Mode.
2. **Notifications** — Heads-up replies, scheduled reminders, and Always Listen controls.
3. **Display Over Other Apps** — Floating assistant orb bubble.
4. **Media & Chosen Files** — Attaching photos or documents via Android's secure picker.

Every card updates immediately with a green **Allowed** badge when granted (motion is skipped automatically if Android *Remove animations* is enabled). Tapping **Continue** skips any ungranted permissions safely without blocking the app and advances to API key setup.

### 2. Google Gemini API Key Setup
1. Open [Google AI Studio API Keys](https://aistudio.google.com/apikey) and sign in with your Google account.
2. Click **Create API key** (`AIza...` or `AQ....`).
3. Paste the key on the Gemini API Setup screen (or **Settings -> Gemini API Key**) and tap **Save & Connect**.
4. Jarvis trims whitespace automatically, encrypts the key in **Android Keystore AES-256-GCM** (excluded from cloud backups), discovers the newest eligible free-tier `generateContent` Gemini model, and launches **directly into Chat**.

### 3. Accessibility Automation Setup (Optional)
- To allow Jarvis to perform explicit multi-step UI automation (opening apps, scrolling, reading safe screen text, pasting text, or pressing Send when confirmed), open **Settings -> Accessibility Setup Wizard** (or **Permissions -> Accessibility Helper Service -> Open Settings**).
- Under Android *Installed Apps*, enable **Jarvis Device Control Helper**.
- Safety guardrails ensure Jarvis never reads or interacts with lock screens, `FLAG_SECURE` windows, password/PIN fields, permission dialogs, or security confirmation screens.

### 4. Mic, Auto Speech, Phonetic Mode & Notifications
- **Chat Mic vs Voice Mode Orb:** Tapping the microphone inside Chat dictates and sends messages **only inside the current conversation** without opening Voice Mode or animating the Voice Orb. Voice Mode (`Voice` tab) operates independently with the animated Orb.
- **Auto Voice Speech Mode & Phonetic Mode (BN):** Both default to **Off** and stay synchronized between Chat and Voice Mode. Enabling **Phonetic (BN)** transliterates Banglish/English-phonetic text into Bangla Unicode and instructs Gemini to respond in clear Bangla script.
- **Notifications (Android 13+):** Allow Notifications to receive background AI replies (tapping opens the saved thread), reminders, and quick-action Open buttons when background app launches are blocked by Android.

### 5. Always Listen & Battery Impact Note
- Enable **Always Listen** in **Settings -> Permissions, Always Listen & Safety** for hands-free background listening.
- Because continuous microphone monitoring and recognition keep a persistent foreground notification active, **Always Listen may increase battery consumption**. You can stop it in 1 tap from the notification's **Stop Listening** button or the Settings switch.
- If Android OEM battery savers stop Always Listen prematurely, tap **Battery Optimization Exemption (Optional)** in Settings or Capabilities.

---

## Build & Test Commands

```bash
# Build Debug APK
./gradlew :app:assembleDebug

# Run Unit & Robolectric Tests
./gradlew :app:testDebugUnitTest
```

---

## Troubleshooting

| Symptom | Likely Cause | What to Do |
| --- | --- | --- |
| **API Key Rejected** banner in Chat | Stored key was revoked or restricted | Chat stays open without erasing your key; tap **Replace Key** to enter a valid Gemini API key. |
| **No Internet** message | Wi-Fi / mobile data lacks validated internet | Jarvis checks `NET_CAPABILITY_INTERNET` + `NET_CAPABILITY_VALIDATED` and retries `1s, 2s, 4s` automatically while online before showing any connection error. Tap **Retry** once back online. |
| **Always Listen stopped / Mic blocked** | Screen locked, mic busy in another app, or permission revoked | Tap the actionable notification alert or open **Settings -> Permissions** to restore Microphone access. |
| **Automation needs Accessibility** | Optional Accessibility service is off | Jarvis executes what Android Intents allow and shows a 1-tap **Enable** button to turn on Accessibility. |
| **Resetting Key & Chats** | Want to clear credentials and start fresh | Tap **Remove Key** in **Settings -> Gemini API Key** to wipe the key, model cache, and chats while keeping initial onboarding completed. |

---

## Limits Outside the App's Control

1. **Google Free-Tier Rate & Quota Limits:** RPM, TPM, and RPD limits are enforced server-side by Google AI Studio and vary by project and region.
2. **Android Background Launch & Permission Dialog Restrictions:** Android blocks apps in the background from opening other apps directly without Accessibility/foreground state, and Android prevents any Accessibility service from auto-clicking system permission/PIN dialogs.
3. **OEM Battery Management:** Vendor-specific battery killers may restrict long-running foreground services unless battery optimization exemption is granted by the user.
4. **Google Gemini Safety Filters:** Server-side safety blocks (`SAFETY`) cannot be overridden client-side.
