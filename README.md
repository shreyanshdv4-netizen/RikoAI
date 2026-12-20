# Riko AI (Android)

Android assistant application powered by Jetpack Compose (Material 3) using the official holographic glass orb logo asset at `app/src/main/res/drawable/riko_logo.jpg`.

## Official Logo Integration

- **Canonical Drawable Asset:** `app/src/main/res/drawable/riko_logo.jpg` (512×512 JPEG preserving the holographic glass orb and white `AI` lettering).
- **App Launcher Icon:**
  - Adaptive icons (`res/mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml`) reference `@drawable/riko_logo` via `@drawable/ic_launcher_foreground` over `#040507`.
  - Density mipmaps (`mipmap-mdpi` through `mipmap-xxxhdpi`) are generated directly from `riko_logo.jpg`.
- **Welcome Screen (`WelcomeScreen.kt`):** Hero `RikoAnimatedOrb` with live outer-ring animation preview controls.
- **Dashboard (`DashboardScreen.kt`):** Header branding, central interactive `RikoAnimatedOrb`, conversation avatar bubbles, state controls, and voice/text composer.
- **Floating Assistant Ball (`FloatingAssistantBall.kt` & `FloatingAssistantService.kt`):** In-app draggable orb HUD plus optional system-wide Android overlay (`SYSTEM_ALERT_WINDOW`) rendering `R.drawable.riko_logo`.

## Outer-Ring State Animations (Around `riko_logo.jpg`)

All animations render strictly outside the circular boundary (`r >= orbRadius * 1.03f`) of `riko_logo.jpg`:

1. **Listening (`RikoAssistantState.LISTENING`):** Staggered expanding sonar ripple rings and reactive audio halo around the glass perimeter.
2. **Thinking (`RikoAssistantState.THINKING`):** Counter-rotating holographic comet arcs and six orbiting neural nodes around the orb.
3. **Speaking (`RikoAssistantState.SPEAKING`):** 36 radial 360-degree harmonic equalizer bars undulating outward from the circular rim.

## Build & Test

```bash
./gradlew assembleDebug testDebugUnitTest
```
