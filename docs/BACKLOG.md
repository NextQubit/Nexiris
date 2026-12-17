# Backlog

## v0.6.0 — Control + how the algorithm treats you (shipped)
- [x] **Soft limits** per section (Instagram Reels, YouTube Shorts); pause screen with Continue always available
- [x] **Zombie-scroll nudge** (streak of quick skips)
- [x] **Intention prompt** when a Reels session starts; **"How did that feel?"** after it ends
- [x] **Bedtime** (optional): lower limit after a chosen time
- [x] **New layout**: Overview (limit rings) · Reels (slimmer) · Insights (new) · Privacy; Limits in Settings
- [x] **Algorithm insights** per app: signals it listens to, memory curve, retention rescue, session depth
      (ads, new creators), ad timing, explore vs exploit, diversity trend, creators it keeps pushing,
      its picture of you vs your attention; headline summary

## v0.6.1 — Habits + notifications (shipped — see CHANGELOG.md)
- [x] Peak-hours heatmap, unlock → first reel, zombie streaks & fatigue curve, Reels → your playlist,
      data cost of scrolling, mood vs topics/time
- [x] Notification audit (content-free): pull-in cost, messages vs bait, channels to switch off

## Toolchain
- [ ] Coordinated upgrade: Kotlin + KSP + Compose BOM + AGP + compileSdk (Dependabot #9, #11, #12 fail
      individually: KSP needs newer Kotlin, Compose needs newer SDK/AGP)

## Later
- v0.7: ad-pattern deep dive, session triggers/endings, weekly report, notification holding,
  mic/camera anomaly flags
- Experiments mode, cloud AI topics (separate build), exact mic-app attribution, more apps, music Wrapped, widget

## v0.5.0 (shipped — see CHANGELOG.md; unticked items moved to v0.6)

Findings from the second device capture (v0.4.0, Instagram, ~20 reels).

### Fix
- [x] **Resume instead of recount** (covers the two items below): if a reel comes back within a few
      seconds of leaving it, continue its existing view rather than starting a new one.
- [x] **Swipe-back recount** (capture 3, YouTube): swiping back to the previous short and
      returning counts the second short twice.
- [x] **Comments / share sheets end the reel.** When the comments sheet (`bottom_sheet_container`,
      `comment_composer_*`) or the share sheet (`direct_private_share_*`) opens over a reel, the
      reel's views leave the active window, the reel is closed, and on return it is counted again.
      In the capture: 24 views recorded for 20 reels, dwell split across duplicates.
      Treat those sheets as "still on the current reel" and keep the view open.

### New signals
- [x] **Engagement events** per reel: comments opened, share sheet opened, saved, liked
      (`like_button` / `save_button` state). Use them in "how fast your feed learns" alongside
      watch time, since they are strong ranking signals.
- [x] **Follow status**: `inline_follow_button` showing "Follow" means you don't follow the
      creator. Show "% of your feed from accounts you don't follow" (100% in the capture).
- [x] **Swipe-back as engagement**: going back to a previous reel is a strong interest signal.
- [x] **"AI-generated profile"** label (creator is an AI persona) — track separately from
      "AI content". Other author-block labels seen: "Translate with AI", "Ray-Ban Meta glasses".

### Ads
- [x] Add **"I'm interested"** to CTAs (lead / sign-up).
- [x] Ads with no button are usually boosted posts: label them "Boosted post" instead of "Unknown".

### Topics
- [x] Keyword topics still put ~2/3 of captions in "Other" (69% on device: 59 of 86 reels):
      Hindi (Devanagari) captions, Hinglish, vehicle names, one-off facts, song edits.
      Decided plan:
  - [x] **Creator memory**: a creator's known topic applies to all their reels.
  - [x] **Teach it**: tap a creator/reel in "Other" to set its topic; remembered per creator.
  - [ ] **Optional cloud AI** (off by default, own API key): daily batch of captions + creator
        names for whatever is still "Other".
  - [x] Re-sort existing history whenever topics improve (captions are already stored).

### From day-1 screenshots
- [x] **Hindi hashtags truncated** ("#प", "#ऋष"): hashtag regex `[\p{L}\p{N}_]` stops at Devanagari
      vowel signs (combining marks). Add `\p{M}`; re-extract hashtags from stored captions.
- [x] **Hide generic hashtags** (#shorts, #viral, #reels, #fyp, #trending, #explore…).
- [x] **Creator display**: no "@" for display names with spaces (YouTube channel names);
      "1 reels" → "1 reel".
- [x] **Hero pill truncation**: "109 · 22%" is cut to "109 ·". Show the count, with "22% of reels"
      as the label.
- [x] Rename ad *type* "Shopping" vs topic "Shopping & deals" so the two lists don't look alike.

### Privacy tab accuracy
- [x] **Mic events are over-counted.** On device: ~259 "microphone" events while Instagram was on
      screen, one per reel (10–22 s each, i.e. the reel's length). Likely playback capture
      (e.g. Live Caption), not the real mic. Record per event, from AudioRecordingConfiguration:
      audio source (`getClientAudioSource`), input device type (built-in mic vs other) and
      `isClientSilenced`; show "real microphone" vs "playing-audio capture" and hide/separate
      the latter.
- [x] **"Unknown" app** = no app opened in the 10 minutes before (phone locked/idle). Label it
      "Phone locked / idle" and flag screen-off use clearly.
- [ ] Investigate exact app attribution via a one-time ADB grant (app-ops access), as the
      system Privacy dashboard does. Verify on Android 16 before committing to it.
- [x] Note in UI: "Pixel Launcher · camera" is usually Face Unlock.

### Security (app side)
- [x] **Release build** (not debuggable), signed with the same key: closes `adb run-as` access
      to the database over USB debugging.
- [x] **App lock**: optional fingerprint / PIN on open.
- [x] **Data retention**: auto-delete after a chosen period (e.g. 90 days) + "Delete everything".
- [ ] Keep any notification audit content-free (package + time only).
- [ ] Cloud AI topics only in a separate build flavour, so the everyday app never gets INTERNET
      (CI already fails the build if INTERNET appears).

### Verified (capture 3)
- [x] YouTube Shorts parsing works on device: creators and Hindi captions read correctly.
- [x] Instagram DM screens captured with layout ids only, no text.

### Facts from captures (for reference)
- Instagram shows a song line on only some reels; every displayed song was parsed.
- Ad CTA buttons ("Shop now", "Install now") can appear a few seconds after the ad starts;
  frame merging already picks them up.
- Roughly 1 in 4–5 Instagram reels was an ad or paid partnership across captures 2–3.
- YouTube Shorts rarely show a song line; most screens have no audio button.
