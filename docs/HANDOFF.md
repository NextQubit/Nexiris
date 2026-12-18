# Nexiris: handoff for a new session

Read this first. It covers everything a new session needs to continue without asking again.
Last updated: 18 Dec 2026, after v0.6.1.

## 1. What this is

- **Nexiris** (working name, not final) is the owner's own Android app for **tracking and controlling their media
  consumption**. It was built for personal use and is sideloaded, not on the Play Store.
- **Play Store release is now being considered** as a trimmed edition (planned as v0.8: a separate build flavour).
  Still open: personal or organisation developer account, and a **public name** (it can't be "Nexiris" on Play).
  Personal developer accounts need 12 testers for 14 days before production.
- The owner is in India (Asia/Kolkata) on a Pixel-like phone running Android 16.
- They use **Instagram mainly and YouTube occasionally**. Other apps (Snapchat, Reddit, X, TikTok) are "in future".
- Repo: **github.com/NextQubit/Nexiris** (description "Activity Tracker APp"). Package `com.nextqubit.nexiris`.

## 2. Where things stand

| Version | Branch / PR | State |
|---|---|---|
| ≤ 0.5.0 | main | merged |
| 0.6.0 | `feature/v0.6.0`, PR #14 (base main) | CI green, **not merged** |
| 0.6.1 | `feature/v0.6.1`, PR #15 (base `feature/v0.6.0`) | CI green, **not merged** |

- **The latest code is on `feature/v0.6.1`**: check it out, not main.
- Next step: when the owner confirms v0.6.1 works on the phone, merge #14 into main, then retarget #15 to main and
  merge it. The owner has not yet reported on v0.6.0 or v0.6.1.
- versionCode 8, versionName 0.6.1. Room DB version 7.
- 0.6.1 APK: run 50023838947, artifact `nexiris-apk`. It expires 14 days after 17 Dec.

## 3. Hard rules (agreed with the owner, do not break)

1. **No INTERNET permission, ever.** CI fails the build if it appears (aapt2 check). It also fails if the APK is
   debuggable.
2. **Notifications are content-free**: store only package, channel id/name, category, time, screen on, removal
   time/reason. **Never the title or text.**
3. **Soft block only**: the pause screen always offers Continue. Nothing is hard-blocked.
4. **Per-app consent**: Reels/Shorts reading only runs for apps the owner enabled (TrackedApps).
5. **Captures never go in the public repo**: tests use synthetic fixtures.
6. **Updates must install over the existing app.** Every build since v0.4.0 is signed with the same key, so
   **never tell the owner to uninstall.**
7. **Signing key is never visible.**
   - The owner's GitHub secret `NEXIRIS_SIGNING_PASSWORD` holds the password. Claude never sees it.
   - The repo only holds the AES-256 encrypted key at `signing/nexiris.p12.enc`.
   - CI decrypts it with openssl pbkdf2 (250k iterations) and deletes it after the build.
8. When the owner says **"review only / no code / just discuss"**, write no code until they ask for a build.
9. After each release, **give the owner the changelog and install steps**.

## 4. Environment and workflow (for Claude sessions)

- The cloud workspace **cannot reach Google Maven or Maven Central**, so the app can't be built or tested locally.
  **CI is the compiler.** Push, then watch:
  - `gh run list -R NextQubit/Nexiris -b <branch> -L 1`
  - `gh run watch <id> --exit-status`
  - Errors: `gh api repos/NextQubit/Nexiris/actions/jobs/<jobId>/logs | grep "e: "`
- **GraphQL is blocked**, so `gh pr view` fails. Use REST instead:
  - Open a PR: `gh api repos/NextQubit/Nexiris/pulls -f title=… -f head=… -f base=…`
  - Check one: `gh api repos/NextQubit/Nexiris/pulls/<n>`
  - Merge: `PUT .../pulls/<n>/merge`
- **Blocked (403):**
  - Creating repos, setting secrets, deleting branches, changing repo settings.
  - Ask the owner to do these instead.
- **Pushing and committing:**
  - Push with `git -c push.negotiate=true push`.
  - Commit with `-c user.name="Claude" -c user.email="noreply@anthropic.com"`.
  - Docs-only commits get `[skip ci]`.
- Work on a feature branch per version, then open a PR. Dependabot is on.
- **APK link for the owner:**
  - Direct download: `https://github.com/NextQubit/Nexiris/actions/runs/<runId>/artifacts/<artifactId>`
  - Get the artifact id: `gh api repos/NextQubit/Nexiris/actions/runs/<id>/artifacts`
  - The download is a zip and needs a GitHub sign-in. Retention is 14 days.
- **Install on the phone:** `adb install -r`, or turn Play Protect off briefly, install, and turn it back on.
  India's Play Protect blocks sideloads of apps with sensitive permissions.
- **Release checklist:**
  1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
  2. Add a CHANGELOG.md entry.
  3. Tick the items in `docs/BACKLOG.md`.
  4. Get CI green.
  5. Open the PR.
  6. Give the owner the changelog and APK link.

## 5. Toolchain

- **Versions:**
  - Kotlin 2.2.0, KSP 2.2.0-2.0.2.
  - AGP 8.11.1, Gradle 8.14.3.
  - Compose BOM 2025.06.01 (material3, material-icons-core).
  - Room 2.8.5, WorkManager 2.10.2, JUnit 4.13.2.
  - minSdk 29, target/compile SDK 36, Java 17.
- **Dependabot #9 (KSP 2.3.15), #11 (Compose BOM 2026.12) and #12 (Kotlin 2.5.0) fail individually.** They need one
  coordinated upgrade: Kotlin, KSP, Compose, AGP and compileSdk together. This is listed in the backlog.
- **CI** (`.github/workflows/build.yml`):
  - Permissions `contents: read`. Actions pinned to SHAs. `persist-credentials: false`.
  - Runs `testDebugUnitTest assembleRelease`.
  - Uploads the artifact `nexiris-apk` as `out/Nexiris-<ver>.apk`.

## 6. Architecture (app/src/main/java/com/nextqubit/nexiris)

| Area | Files | What it does |
|---|---|---|
| App | `NexirisApp.kt`, `MainActivity.kt` | DI container (`container`), DB, UsageSync, settings |
| Media log | `tracking/MediaListenerService.kt` | NotificationListenerService. Logs MediaSession playback and the content-free notification log. Hosts SensorMonitor |
| Screen time | `tracking/UsageSync.kt` | UsageStatsManager events: app foreground time, plus `device_events` (unlock = KEYGUARD_HIDDEN, screen_on). Imports the last 7 days of unlocks once |
| Reels/Shorts | `reels/ReelsAccessibilityService.kt`, `ReelParsers.kt`, `ReelTracker.kt` | Reads IG Reels / YT Shorts from the accessibility tree (creator, caption, audio, hashtags, ads, likes/saves/comments/shares, follow status). A reel that returns within 60 s resumes rather than being counted again |
| Topics | `Classifiers.kt`, `TopicResolver.kt` | Keyword topics, creator memory, tap-to-teach (`RetopicWorker`) |
| Analysis (pure, unit-tested) | `FeedAnalyzer.kt`, `AlgorithmAnalyzer.kt` (MIN_REELS 40), `HabitAnalyzer.kt`, `NotificationAnalyzer.kt` | Sessions/skips; algorithm signals, memory, rescue, depth, ads, picture, variety; habits; notification audit |
| Control | `control/LimitEngine.kt`, `OverlayController.kt`, `SoftControl.kt` | Daily limits, bedtime, zombie nudge (8 skips under 2 s). Accessibility overlay pause screen with audio-focus pause. Continue snoozes 5 min (zombie 10). Intention and mood prompts |
| Privacy | `privacy/SensorMonitor.kt`, `DataUsage.kt` | Mic and camera use log: mic vs audio capture vs muted, from source, device and silenced. Per-app data use, foreground/background, mobile/wifi |
| Data | `data/*` | Room DB v7. Tables: playback, app usage, reels, creator topics, sensor events, session notes, nudges, `notifications`, `device_events`. Migrations up to MIGRATION_6_7 |
| Upkeep | `util/DataKeeper.kt`, `AppSettings.kt` | Retention and "Delete everything" (covers every table). Settings: lock, retention, wallpaper colours, limits, bedtime, prompts |
| Capture | `reels/CaptureStore.kt` | Optional debug capture of screen trees, which the owner shares for parser reviews |
| UI | `ui/*` | Compose. Tabs: Overview (limit rings), Reels, Insights, Privacy. Settings screen. Biometric app lock |

**Insights tab:** a switch at the top with three views: **Algorithm · Habits · Notifications**.
- Algorithm and Habits are per app (IG or YT) over the last 7 days.
- Notifications covers all apps.
- Channel rows open `Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS`, falling back to the app's notification page.

**Permissions the owner grants:**
- Notification access.
- Usage access.
- Accessibility (Reels reading and overlays).
- Battery optimisation exemption.

## 7. Release history (details in CHANGELOG.md)

- **0.1:** media and screen time.
- **0.2–0.3:** Reels/Shorts tracking, ads, parsers tuned on captures, Android 16 UI.
- **0.4:** per-app consent, feed patterns, Privacy tab (mic/camera, background data), stable signing key.
- **0.5.0:**
  - Fixed double counting.
  - Engagement and follow status.
  - Creator topic memory and tap-to-teach.
  - Colour UI, app lock, retention.
  - Mic vs audio-capture labels.
  - Hardened CI.
- **0.6.0:** soft limits, bedtime, zombie nudge, intention and mood prompts, limit rings, Insights tab (algorithm
  analysis).
- **0.6.1:** Habits view and content-free notification audit. Details:
  - Habits: heatmap, unlock → first reel, pickups, fatigue, zombie runs, Reels → playlist, mood by time, data cost.
  - Notification audit: pull-ins, messages vs bait, channels worth switching off, timing.

## 8. Known issues and findings

- **YouTube Shorts parsing isn't confirmed on the owner's phone yet.** Ask for a capture if numbers look off.
- **"Instagram used the mic 259×"** was probably audio playback capture, not the microphone. Since v0.5 the app
  labels MIC vs AUDIO. The owner was advised to run a green-dot test.
- **Topic keywords miss** Hindi-script captions, vehicles, facts and song edits. Creator memory and tap-to-teach
  cover part of this. A cloud-AI topic switch would need a separate build because of the no-internet rule.
- **Old branches the owner should delete by hand:** `feature/v0.1-tracking`, `feature/v0.2-reels`,
  `feature/v0.4-safety`, `ci/hardening`.
- **Advice already given:** make the repo private, enable 2FA, add a main-branch ruleset.

## 9. Backlog (also in docs/BACKLOG.md)

- **Toolchain:** the coordinated upgrade (Dependabot #9, #11, #12).
- **v0.7:**
  - Ad-pattern deep dive.
  - Session triggers and endings.
  - Weekly report.
  - Notification holding: batch bait notifications.
  - Mic/camera anomaly flags.
- **Later:** experiments mode, cloud AI topics (separate build), exact mic-app attribution, more apps (Snapchat,
  Reddit, X, TikTok), music Wrapped, home-screen widget.
- **v0.8:** Play Store edition. Open questions:
  - Which features are trimmed.
  - The prominent Accessibility disclosure and declaration.
  - The public name.
  - The developer account type.
  - The Insights view is the main differentiator against the existing Reels blockers on Play.

## 10. How to start a new session

1. `git clone` the repo, then `git checkout feature/v0.6.1` (or main, once #14 and #15 are merged).
2. Read this file, `CHANGELOG.md` and `docs/BACKLOG.md`.
3. Ask the owner how v0.6.1 is behaving on the phone before starting new work. Then merge or fix, and move on to
   the toolchain upgrade or v0.7 as the owner chooses.
