# Jarvis AI Assistant (Android)

**Jarvis** is an Android AI assistant built in Kotlin and Jetpack Compose (`minSdk 26`, `targetSdk 36`). It connects directly to Google Gemini using **only a Google Gemini API key** — no manual model setup, no model picker, and no legacy Gemini models.

---

## Key Capabilities

- **One-Step Gemini API Key Setup:** Enter your Gemini API key once in onboarding or **Settings -> Gemini API Key**. Whitespace is trimmed automatically, and the key is encrypted with **Android Keystore AES-256-GCM** (never saved in plaintext or written to logs).
- **Automatic Model Discovery & Fallback:** On key save (and every 24 hours, or when the key changes), Jarvis queries Google's `/v1beta/models` endpoint, excludes deprecated, legacy, unstable, paid-only, and Gemini `2.x` or older models, sorts eligible free-tier `generateContent` models newest-first, and automatically falls back across discovered models on rate limit (`429`), quota, or model-unavailable (`404`) errors.
- **Unbreakable Chat & Draft Survival:** Messages sent while a response is streaming queue automatically (FIFO), requests support instant **Cancel**, explicit errors always expose a **Retry** button, and conversation IDs and unsent input drafts survive rotation and process recreation.
- **Natural AI Voice & Lite Mode:** Includes Lite Mode defaults for low-end devices, Gemini AI natural speech personas with automatic Android Neural TTS fallback, and multilingual voice/chat support.
- **Real-Time Heads-Up Notifications & Persistent Reminders:** High-importance heads-up notifications alert you when a reply finishes in the background (tapping opens the exact conversation) or when a scheduled reminder fires (`AlarmManager` + Room persistence across restarts and device reboots).

---

## Setup Steps

### 1. Build or Install
- **Prebuilt APK:** Download `Jarvis-AI-v3.0.0-debug.apk` from the repository's **Releases** page and install it on an Android 8.0+ (`minSdk 26`) device.
- **Build from Source:**
  ```bash
  ./gradlew :app:assembleDebug
  ```
  Run unit and Robolectric tests locally:
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```

### 2. How to Get a Google Gemini API Key
1. Open [Google AI Studio API Keys](https://aistudio.google.com/apikey) and sign in with your Google account.
2. Click **Create API key** and select (or create) a Google Cloud project.
3. Copy the generated key (`AIza...` or `AQ....`).
4. Open **Jarvis** -> onboarding screen or **Settings -> Gemini API Key**, paste the key, and tap **Save & Connect**.

> Jarvis automatically discovers the newest free-tier Gemini model available for your key and validates it with a lightweight request.

### 3. How to Grant Notification Permission (Android 13+)
- During onboarding or inside **Settings -> Notifications & Reminders**, tap **Enable Notifications** (or **Permissions**) and select **Allow** on the system prompt.
- If you previously denied notifications, Jarvis continues working normally and shows a non-blocking link in **Settings -> App Settings**. Open **Android Settings -> Apps -> Jarvis -> Notifications** and enable notifications to receive heads-up alerts for background replies and reminders.

---

## Troubleshooting

| Symptom | Likely Cause | What to Do |
| --- | --- | --- |
| **Invalid API Key** on save | Key is incomplete, revoked, or belongs to a disabled project | Re-copy the full key from Google AI Studio (`AIza...` or `AQ....`), paste again in **Settings -> Gemini API Key**, and tap **Save & Connect**. |
| **No Internet Connection** | Wi-Fi/mobile data off or captive portal | Reconnect to the internet and tap **Retry** in Settings or on the chat error banner. |
| **Rate Limit Reached / Quota Exceeded** | Free-tier requests-per-minute or daily limit exhausted | Jarvis automatically tries alternate newest models first. Wait a minute and tap **Retry**, or check your Google AI Studio usage. |
| **Request Timed Out (60s)** | Slow network or busy Gemini servers | Tap **Cancel Request** if stuck, check connectivity, and tap **Retry**. |
| **Heads-Up Notifications Not Appearing** | `POST_NOTIFICATIONS` denied, Do Not Disturb on, or battery optimization active | Open **Settings -> Notifications & Reminders -> App Settings** to enable high-priority notifications and disable aggressive battery restriction for reminders. |
| **Resetting Everything** | Want to switch keys or clear local data | Tap **Remove Key** in **Settings -> Gemini API Key** to wipe the encrypted key, cached model list, and conversation state. |

---

## Limits Outside the App's Control

Because Jarvis communicates directly with Google's Gemini API using your personal key, the following behaviors depend on Google and Android OS policies rather than the app itself:
1. **Google Free-Tier Quotas & Rate Limits:** Requests per minute (RPM), tokens per minute (TPM), and daily request limits (RPD) are enforced server-side by Google AI Studio and vary by account, region, and billing tier.
2. **Model Availability per Key & Region:** Jarvis can only use `generateContent` models (`>= 3.0`) that Google's `/v1beta/models` endpoint returns as active and free-tier eligible for your API key and country/region. If all eligible models experience outages or exhausted daily quotas simultaneously, no new replies can be generated until quotas reset.
3. **Android Exact Alarm & Battery Restrictions:** On Android 12+ (`API 31+`), if "Alarms & reminders" exact alarm access is restricted or a manufacturer kills background processes aggressively (Doze/OEM battery savers), Android may deliver scheduled reminder notifications slightly inexactly.
4. **Safety Filters:** Prompts or outputs flagged by Google Gemini server-side safety policies (`promptFeedback` / `SAFETY`) cannot be bypassed by the client and require rephrasing the prompt.
