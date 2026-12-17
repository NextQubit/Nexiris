# Nexiris

A personal Android app for tracking (and later controlling) your own media consumption.
It's meant to be sideloaded, not published on the Play Store, so it's free to use APIs that Play restricts.

> Working name. Package: `com.nextqubit.nexiris`.

## What v0.1 does

- **Media log.** Follows every active media session (Spotify, YouTube, YT Music, podcast apps, …)
  and records each item played: title, artist or channel, app, and how long it actually played
  (paused time isn't counted).
- **Screen time.** Reads per-app foreground time from Android's usage stats.
- **Stats screen.** Today and the last 7 days: media time by app, most-played items, screen time
  by app, and recently played.

All data stays on the phone in a local Room database. Nothing is uploaded anywhere.

## How it works

| Piece | Android API | File |
|---|---|---|
| Now-playing tracking | `NotificationListenerService` → `MediaSessionManager.getActiveSessions` | `tracking/MediaListenerService.kt` |
| Screen time | `UsageStatsManager.queryEvents`, hourly via WorkManager and whenever the app opens | `tracking/UsageSync.kt` |
| Storage | Room (`playback`, `app_usage` tables) | `data/` |
| UI | Jetpack Compose + Material 3 | `ui/` |

## Install

1. Get the APK: either download `nexiris-debug-apk` from the latest successful
   [Build](../../actions/workflows/build.yml) run, or build it yourself with `./gradlew assembleDebug`.
2. Install it with `adb install -r app-debug.apk`. ADB installs aren't affected by Android's
   developer-verification rules.
3. Open Nexiris and switch on what the **Finish setup** card asks for:
   - **Media access** (notification access). On Android 13+, if the switch is greyed out, open
     *App info → ⋮ → Allow restricted settings* first.
   - **Usage access**
   - **Unrestricted battery**. Xiaomi, OnePlus, Vivo and similar phones may also need autostart
     enabled and the app locked in recents.

## Roadmap

- [ ] **v0.2: Detection.** An Accessibility Service that tells Shorts and Reels apart from normal
      videos, counts swipes, and logs per-section time.
- [ ] **v0.3: Limits.** Per-section time budgets, an overlay that interrupts you, an "intention"
      prompt before opening an app, and a sleep timer that pauses any player.
- [ ] **v0.4: Enforcement.** Suspending apps through Shizuku at set times, and a local-VPN
      DNS block list.
- [ ] Importing Google Takeout (YouTube history) and Spotify extended streaming history.
- [ ] Desktop agent and sync (possibly via ActivityWatch).
