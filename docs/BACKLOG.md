# Backlog

## v0.5.0 (planned, ship together)

Findings from the second device capture (v0.4.0, Instagram, ~20 reels).

### Fix
- [ ] **Resume instead of recount** (covers the two items below): if a reel comes back within a few
      seconds of leaving it, continue its existing view rather than starting a new one.
- [ ] **Swipe-back recount** (capture 3, YouTube): swiping back to the previous short and
      returning counts the second short twice.
- [ ] **Comments / share sheets end the reel.** When the comments sheet (`bottom_sheet_container`,
      `comment_composer_*`) or the share sheet (`direct_private_share_*`) opens over a reel, the
      reel's views leave the active window, the reel is closed, and on return it is counted again.
      In the capture: 24 views recorded for 20 reels, dwell split across duplicates.
      Treat those sheets as "still on the current reel" and keep the view open.

### New signals
- [ ] **Engagement events** per reel: comments opened, share sheet opened, saved, liked
      (`like_button` / `save_button` state). Use them in "how fast your feed learns" alongside
      watch time, since they are strong ranking signals.
- [ ] **Follow status**: `inline_follow_button` showing "Follow" means you don't follow the
      creator. Show "% of your feed from accounts you don't follow" (100% in the capture).
- [ ] **Swipe-back as engagement**: going back to a previous reel is a strong interest signal.
- [ ] **"AI-generated profile"** label (creator is an AI persona) — track separately from
      "AI content". Other author-block labels seen: "Translate with AI", "Ray-Ban Meta glasses".

### Ads
- [ ] Add **"I'm interested"** to CTAs (lead / sign-up).
- [ ] Ads with no button are usually boosted posts: label them "Boosted post" instead of "Unknown".

### Topics
- [ ] Keyword topics still put ~2/3 of captions in "Other" (69% on device: 59 of 86 reels):
      Hindi (Devanagari) captions, Hinglish, vehicle names, one-off facts, song edits.
      Decided plan:
  - [ ] **Creator memory**: a creator's known topic applies to all their reels.
  - [ ] **Teach it**: tap a creator/reel in "Other" to set its topic; remembered per creator.
  - [ ] **Optional cloud AI** (off by default, own API key): daily batch of captions + creator
        names for whatever is still "Other".
  - [ ] Re-sort existing history whenever topics improve (captions are already stored).

### From day-1 screenshots
- [ ] **Hindi hashtags truncated** ("#प", "#ऋष"): hashtag regex `[\p{L}\p{N}_]` stops at Devanagari
      vowel signs (combining marks). Add `\p{M}`; re-extract hashtags from stored captions.
- [ ] **Hide generic hashtags** (#shorts, #viral, #reels, #fyp, #trending, #explore…).
- [ ] **Creator display**: no "@" for display names with spaces (YouTube channel names);
      "1 reels" → "1 reel".
- [ ] **Hero pill truncation**: "109 · 22%" is cut to "109 ·". Show the count, with "22% of reels"
      as the label.
- [ ] Rename ad *type* "Shopping" vs topic "Shopping & deals" so the two lists don't look alike.

### Privacy tab accuracy
- [ ] **Mic events are over-counted.** On device: ~259 "microphone" events while Instagram was on
      screen, one per reel (10–22 s each, i.e. the reel's length). Likely playback capture
      (e.g. Live Caption), not the real mic. Record per event, from AudioRecordingConfiguration:
      audio source (`getClientAudioSource`), input device type (built-in mic vs other) and
      `isClientSilenced`; show "real microphone" vs "playing-audio capture" and hide/separate
      the latter.
- [ ] **"Unknown" app** = no app opened in the 10 minutes before (phone locked/idle). Label it
      "Phone locked / idle" and flag screen-off use clearly.
- [ ] Investigate exact app attribution via a one-time ADB grant (app-ops access), as the
      system Privacy dashboard does. Verify on Android 16 before committing to it.
- [ ] Note in UI: "Pixel Launcher · camera" is usually Face Unlock.

### Security (app side)
- [ ] **Release build** (not debuggable), signed with the same key: closes `adb run-as` access
      to the database over USB debugging.
- [ ] **App lock**: optional fingerprint / PIN on open.
- [ ] **Data retention**: auto-delete after a chosen period (e.g. 90 days) + "Delete everything".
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
