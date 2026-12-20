# Riko AI (Android) — v1.1.0

Live conversational Android voice assistant powered by **Gemini 4 Hydrogen** and Jetpack Compose (Material 3), featuring the official holographic glass orb logo asset at `app/src/main/res/drawable/riko_logo.jpg`.

## Direct Android Phone APK Download

- **1-Click Phone Download (`RikoAI.apk`):**
  `https://github.com/shreyanshdv4-netizen/RikoAI/releases/latest/download/RikoAI.apk`

## Key Features

- **Real-Time Voice Assistant (`RikoVoiceEngine` + `RikoAiClient`):**
  - Live speech-to-text (`SpeechRecognizer` with real-time voice amplitude & live partial transcripts).
  - Multi-turn conversational intelligence powered by `gemini-4-hydrogen` (`Interactions API` + Vertex Express fallback).
  - Natural spoken replies via Android `TextToSpeech` synchronized with Riko's outer-ring **Speaking** animation.
- **Hands-Free `"Riko"` Wake Word → Bottom-Center Pop-Up Ball (`WakePopBottomBall`):**
  - Continuously listens in low-overhead wake-word standby when enabled.
  - Saying **`"Riko"`** (or `"Hey Riko"`) immediately pops up the holographic Riko orb at the **bottom-center** of the screen with a spring bounce entrance, live speech caption pill, and outer-ring Listening → Thinking → Speaking animations.
- **Official Logo Asset (`app/src/main/res/drawable/riko_logo.jpg`):**
  - Preserved untouched across the App Launcher Icon, Welcome Screen, Dashboard, Draggable Floating Assistant Ball, System Overlay (`FloatingAssistantService`), and Bottom-Center Wake-Word Pop-Up Ball.
  - All animations (**Listening** sonar ripples, **Thinking** counter-rotating orbital comets, **Speaking** 36-bar radial harmonic equalizer) render strictly around the outer perimeter (`r >= orbRadius * 1.03f`).

## Build & Test

Set `RIKO_API_KEY` in your environment (or `riko.api.key=...` in untracked `local.properties`), then run:

```bash
./gradlew testDebugUnitTest assembleRelease assembleDebug
```
