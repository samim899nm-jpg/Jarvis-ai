# JARVIS AI 5.0 — Android AI Assistant & Phone Control

A modern Kotlin & Jetpack Compose AI assistant featuring holographic cosmos UI, multi-provider dynamic AI discovery, permanent memory across multi-page chats, real-time duplex voice AI calls, natural male & female AI voice selection, floating overlay orb, live web search, and real Android device & app control.

## Key Features
- **Holographic Cosmos UI (19 Screens):** Splash, Home Dashboard, Multi-Page AI Chat, Voice Assistant, Live AI Calling, 3D Neural Orb Showcase, Floating Assistant Hub, Device & App Hub, AI Model Manager, Voice Studio, History, Live Web Search & Browser, AI Tools Center, Contacts & Calling, Files & PDF Renderer, Notifications Hub, Settings Center, Permissions Hub, Notes Workspace, and About 5.0.
- **Multi-Provider Dynamic Model Discovery:** Auto-detects API keys across Gemini, OpenAI, Groq, OpenRouter, Claude, and DeepSeek, selecting the top responsive models dynamically and failing over past slow-thinking models.
- **Full Android App & Phone Control:** Real `PackageManager` discovery with icons, disabled-app feedback, multi-match disambiguation, recently launched apps memory, default/alternate browser routing, Contacts call/SMS actions, system hardware controls, and optional Accessibility Screen Control.
- **Real-Time AI Calling & Voice Studio:** Debounced duplex call lifecycle (`IDLE -> CONNECTING -> SPEAKING -> LISTENING -> THINKING`), speaker/mute controls, live scrolling transcript, and strict Male/Female voice profile filtering across Gemini Natural Voices and Android TTS.
- **Real Web Search & Document Engine:** DuckDuckGo + Wikipedia live search results, in-app WebView summarization, external browser routing, Photo Picker, SAF documents, and multi-page `PdfRenderer` inspection.
- **Privacy & Security:** Android Keystore AES-256-GCM encrypted key storage (`SecureCredentialStore`), zero-permission Photo Picker & SAF, clean confirmation gates for sensitive actions, and honest reporting when Android OS permissions restrict an action.

## Build & Verify Locally
```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
