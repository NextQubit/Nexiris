# Nexiris

A personal Android app for tracking (and later controlling) your own media consumption.
It's meant to be sideloaded, not published on the Play Store, so it's free to use APIs that Play restricts.

> Working name. Package: `com.nextqubit.nexiris`.

## What it does

- **Media log.** Follows every active media session (Spotify, YouTube, YT Music, podcast apps, …)
  and records each item played: title, artist or channel, app, and how long it actually played
  (paused time isn't counted).
- **Screen time.** Reads per-app foreground time from Android's usage stats.
- **Reels & Shorts** (Accessibility service, Instagram + YouTube only): counts every reel you
  scroll past and how long you stayed; creator, caption, hashtags, song; topic from an on-device
  keyword list; "AI content" labels.
- **Ads**: Instagram "Ad"/"Sponsored" and YouTube "Sponsored" reels, sorted by the ad's button
  (app install, shopping, lead/sign-up, awareness) and by what they sell; creator promos (paid
  partnerships, affiliate product tags) counted separately.
- **Per-app consent**: the Reels reader only reads apps you switch on (all off by default).
- **Feed patterns**: how fast the feed serves more of a topic after you linger on it, top topic
  per day, sessions (rabbit holes, late night), and skip rate by topic.
- **Privacy tab**: when the mic or a camera was in use (with the app on screen, and a flag if the
  screen was off), and per-app background data use from Android's network accounting.
- **Soft limits**: daily limits for Reels/Shorts with a pause screen (Continue always works),
  zombie-scroll nudge, optional bedtime, intention and mood prompts.
- **Insights**: how the algorithm treats you (signals it listens to, memory, retention rescue,
  session depth and ads, its picture of you, variety, pushed creators) plus habits.
- **Stats screen**: Overview, Reels, Insights and Privacy tabs.
- **Capture mode**: records Reels/Shorts screen labels as text so detection can be tuned to a device.

All data stays on the phone in a local Room database. Nothing is uploaded anywhere.

## How it works

| Piece | Android API | File |
|---|---|---|
| Now-playing tracking | `NotificationListenerService` → `MediaSessionManager.getActiveSessions` | `tracking/MediaListenerService.kt` |
| Screen time | `UsageStatsManager.queryEvents`, hourly via WorkManager and whenever the app opens | `tracking/UsageSync.kt` |
| Storage | Room (`playback`, `app_usage` tables) | `data/` |
| UI | Jetpack Compose + Material 3 | `ui/` |

## Signing

CI signs every APK with the same key so updates install over each other. The key is stored in
`signing/` only in AES-256 encrypted form; the password exists only in the
`NEXIRIS_SIGNING_PASSWORD` repository secret. Keep that password safe; without it the key cannot
be used.

CI hardening: read-only token, actions pinned to commits (Dependabot keeps them current), the
decrypted key is deleted after each build, and the build fails if the APK ever requests the
INTERNET permission.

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

- [x] **v0.2–0.3: Detection.** Reels/Shorts counting, ads, topics, tuned with a device capture.
- [ ] Better topics: optional AI classification of captions.
- [ ] **v0.3: Limits.** Per-section time budgets, an overlay that interrupts you, an "intention"
      prompt before opening an app, and a sleep timer that pauses any player.
- [ ] **v0.4: Enforcement.** Suspending apps through Shizuku at set times, and a local-VPN
      DNS block list.
- [ ] Importing Google Takeout (YouTube history) and Spotify extended streaming history.
- [ ] Desktop agent and sync (possibly via ActivityWatch).
