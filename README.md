# Riko AI (Android) — v1.2.0

Hands-free conversational Android voice & background phone-control assistant powered by **Gemini 4 Hydrogen** and Jetpack Compose (Material 3), featuring the official holographic glass orb logo asset at `app/src/main/res/drawable/riko_logo.jpg`.

## Direct Android Phone APK Download

- **1-Click Phone Download (`RikoAI.apk`):**
  `https://github.com/shreyanshdv4-netizen/RikoAI/releases/latest/download/RikoAI.apk`

## What's New in v1.2.0

- **Hands-Free Conversation Mode (Repetitive Auto-Listening):**
  - Tap once (or say `"Riko"` once) and talk back-and-forth continuously — as soon as Riko finishes speaking a reply, the microphone automatically re-opens for your next turn without tapping the mic again.
- **Human Turn-Waiting (`RikoTurnDetector`):**
  - Generous conversational pause windows plus mid-sentence incomplete-phrase buffering ensure Riko waits patiently until you finish your full question before replying, and speaks back with natural offline high-quality `TextToSpeech` cadence.
- **Zero-Lag GPU Orb Architecture:**
  - Animation clock and throttled microphone amplitude are read strictly inside the GPU `Canvas` draw phase with pre-allocated gradient color stops — eliminating Composable tree recompositions and GC stutter.
- **Background Phone Control System (`RikoBackgroundService` + `RikoDeviceController`):**
  - Runs as a foreground microphone service so Riko keeps working in the background over your Home Screen or other apps:
    - *"Riko open YouTube"* / *"Riko open WhatsApp"* / *"Riko open Wi-Fi settings"* (or any installed app on your phone)
    - *"Riko install Telegram"* / *"Riko install an app"* (opens Google Play Store straight to the app's Install page)
    - *"Riko search what is a star"* (launches Google Search and speaks a concise human summary aloud)
    - *"Riko search lo-fi music on YouTube"* / *"Riko turn on flashlight"*

## Build & Test

```bash
./gradlew testDebugUnitTest assembleRelease assembleDebug
```
