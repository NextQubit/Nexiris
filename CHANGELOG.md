# Changelog

## 0.6.6 — 18 Dec 2026

- **Reddit.** Switch it on under Reels → "Apps Nexiris may read". Each post you scroll past is counted
  once (the one in the middle of the screen), as a video, image, or text & link post. Promoted posts
  count as ads. Videos opened full screen are counted with their time. The subreddit is used for
  topics, so "Sort these yourself" and Smarter topics work on subreddits too. Insights has a Reddit
  chip. Daily limits don't cover Reddit yet; bedtime and the skip nudge do.
- **New floating counter.** A glass card with an "iris" orb and the count. Drag it anywhere; it stays
  where you leave it. Tap to shrink it to just the orb. The orb is green, turns amber as a session gets
  long (or at 70% of your limit) and red and sleepy past it. It pops for each new item and flashes red
  on an ad. Says "reels", "Shorts" or "posts" depending on the app.
- **Safety net.** A screen Nexiris can't read is skipped and logged instead of stopping the app.
  Errors and crashes are kept in a small log on the phone.
- **Help improve Nexiris** (Settings): "Share crash report" and "Share usage report". Usage reports
  are totals only (counts, time, ads, topics), never captions, titles, creators, subreddits or
  hashtags. You see the full text before choosing where to send it. The app still has no internet.
- **Warning when counting stops.** If Nexiris reads lots of screens in an app for two days without
  recognising anything (usually because the app changed after an update), the home screen says so.
- Release builds now fail when the signing key is missing, so an APK that can't update the installed
  app is never made. Pull requests without the key still build, for checking only.

## 0.6.5 — 18 Dec 2026

- **Capture also records Reddit** while capture is on, so a Reddit reader can be written. Text is
  kept only on screens with a video player; elsewhere in Reddit only layout names.

## 0.6.4 — 18 Dec 2026

- **Floating counter** over Reels and Shorts (on by default; Settings → Limits): a small see-through pill
  at the top with this session's time, how many reels, and what the one on screen is (Ad, Promo or
  its topic). Taps go straight through it. It hides under the pause screen and when you leave the feed.

## 0.6.3 — 18 Dec 2026

- **Smarter topics (on-device AI), off by default.** Settings → Smarter topics. Gemini Nano, the model
  built into the phone, sorts reels that keywords left in "Other", using the caption, hashtags,
  creator and song. One answer per creator, so their other reels follow. Your own picks still win.
  Android only allows this while the app is open, so it sorts in batches while Nexiris is on screen.
  Nothing is sent anywhere; the app still has no internet access.
- Keywords now also match inside hashtags (#geopolitics, #mypahadlife).
- **Capture limit is a choice:** stop after 400, 1,000 or 2,000 screens, or run until you switch it off.
  Settings shows the file size.
- Database v8 (adds the AI topic per reel).

## 0.6.2 — 18 Dec 2026

- **Welcome screens on first start:** what the app does, that nothing leaves the phone, and each
  access it asks for (usage, notifications, accessibility, battery), why, and what it keeps.
- **YouTube incognito is never recorded.** When YouTube shows it's in incognito, nothing is saved:
  not in Recently/Most played, not as Shorts, not in captures. It ends when you turn incognito off,
  or 90 minutes after YouTube was last on screen (as YouTube does). Needs YouTube switched on for
  Reels tracking, since that's how the app sees the screen.
- **Far fewer reels in "Other":** many more keywords (Hindi too), a new **Life & family** topic,
  creator handles count ("…astrology", "…rider"), and a reel that's just a named song counts as music.
  On the last capture, Other dropped from 25 of 33 creators to 7. Past reels are re-sorted once.
- **"Help sort Other" is now "Sort these yourself"**, and says nothing is sent anywhere.

## 0.6.1 — 17 Dec 2026

The Insights tab now has a switch at the top: **Algorithm · Habits · Notifications**.

### Habits (per app, last 7 days)
- **Peak hours:** a day × hour heatmap of Reels/Shorts minutes, and your peak hour.
- **Unlock → first reel:** how soon after your first unlock of the day (after 4 am) you open the feed,
  and how many days that was within 15 minutes.
- **Pickups:** unlocks per day. The last 7 days are imported once from Android's records.
- **Fatigue curve:** time per reel and skip rate at reels 1–10, 11–25, 26–50 and 51+ of a session.
- **Zombie scrolling:** runs of 8+ reels each skipped in under 2 seconds, per day.
- **Reels → your playlist:** songs you heard in Reels, then played yourself in a music app.
- **Mood by time of day**, from the "How did that feel?" check-ins.
- **Data cost of scrolling:** the app's data use spread over the reels you saw, with the mobile-data
  and background shares.

### Notifications (all apps, content-free)
- Nexiris now logs each notification's **app, channel, time, whether the screen was on, and whether
  you tapped or swiped it**. It **never stores the title or text**.
- **Pulled back in:** taps that led straight into Reels/Shorts, and the scrolling that followed.
- **Who sends what:** per app, messages vs activity vs suggestions vs promotions, and tap rate.
- **Worth switching off:** bait channels, most costly first. **Tap one to open that channel's Android
  setting** and turn it off.
- **When they arrive:** by hour, at night (11 pm–6 am), and while the phone was locked.

### Other
- Database version 7 (notification and unlock tables). Retention and "Delete everything" cover them.

## 0.6.0 — 17 Dec 2026

### Control (soft limits)
- **Daily limits** for Instagram Reels and YouTube Shorts (Settings → Limits). Over the limit, a
  **pause screen** covers the reel and pauses its sound; **Continue 5 min** always works, **Close**
  goes to the home screen.
- **Zombie-scroll nudge:** the same pause after 8 quick skips in a row.
- **Bedtime** (optional): from a chosen time until 6 am, pause after a shorter time per session.
- **"Why are you here?"** (optional) when a Reels session starts, and **"How did that feel?"** after
  sessions of 3+ minutes. One tap; ignore them and they disappear.
- Overview shows **today's limits as rings**.

### Insights tab (new) — how the algorithm treats you
Per app, last 7 days:
- **In short:** the strongest patterns in plain sentences.
- **What it listens to:** how much liking, saving, opening comments, sharing, swiping back and
  lingering each pull a topic into your next reels.
- **How long it remembers** a signal: next 5 reels, 6–20, 21–50, next session, next day.
- **When you're about to leave:** whether it serves a favourite right after a run of skips.
- **Deeper into a session:** ads, new creators and favourite topics at reels 1–20, 21–50, 51+;
  ad cadence and whether ads follow your interest.
- **Its picture of you:** topics pushed more than you watch, and the reverse.
- **Variety:** daily diversity, top-3 share, new creators.
- **Creators it keeps pushing** that you always skip.
- **You and your limits:** pauses shown and closed, moods (and moods by topic), intentions vs time spent.
- Topics it picked up on, sessions and skips moved here from the Reels tab.

### Other
- Four tabs: Overview · Reels · Insights · Privacy.
- Library updates (build actions, Room).

## 0.5.0 — 17 Dec 2026

### Fixed
- **No more double-counted reels.** Opening comments or the share sheet keeps the reel open, and a
  reel that comes back within a minute (quick trip to another app, swiping back) continues its
  earlier view instead of being counted again.
- **Hindi hashtags** are read in full (e.g. `#ऋषिकेश`, not `#ऋष`); existing ones are re-read.
- **Mic over-counting:** each mic/camera event now records where the audio came from. "MIC" means
  a real microphone; "AUDIO" is audio capture that isn't the mic (e.g. of what's playing).
- "Unknown" app is now labelled **"Phone locked / idle"**; short camera use on the home screen is
  marked **"probably Face Unlock"**.
- Ads number on the Reels header no longer cut off; creator names with spaces (YouTube channels)
  shown without "@"; "1 reel" instead of "1 reels".

### New
- **Engagement tracking** per reel: liked, saved, comments opened, shared, swiped back.
- **Who fills your feed:** % of reels from accounts you don't follow, and reels from
  **AI-generated profiles**.
- **How fast your feed learns** now reacts to engagement as well as to lingering.
- **Better topics:** a creator's usual topic fills in vague captions ("creator memory"), and you
  can **tap any creator to set their topic** ("Help sort Other", Top creators). Your whole history
  is re-sorted.
- Generic hashtags (#shorts, #viral, #reels, #fyp…) hidden and ignored for topics.
- Ad types renamed so they don't look like topics: Install app, Buy / shop, Sign up / lead,
  Learn more, **Boosted post** (ads with no button). "I'm interested" recognised.
- **Settings** (gear icon): app lock, history retention, Delete everything, wallpaper colours,
  capture mode.

### Security
- **App lock:** fingerprint or screen lock to open Nexiris; locks again 30 s after leaving; hidden
  from the Recents preview while on.
- **Keep history for** 30 / 90 / 180 days / 1 year / forever, with automatic daily clean-up.
- **Delete everything** button.
- The installed APK is now a **release build** (not debuggable), so a computer with USB debugging
  can't copy the database. CI fails if the APK is ever debuggable or requests internet access.

### Look
- Nexiris colours by default (teal, violet, coral) instead of wallpaper greys; vivid gradient
  headers, one colour per topic, coloured bars, avatars, badges and navigation.

### Deferred to 0.6
- Optional cloud AI topics (needs internet, so it will ship as a separate build).
- Exact app attribution for mic use (needs Android access still to be verified).

## 0.4.0 — 16 Dec 2026
- Per-app consent for the Reels reader (all apps off by default).
- Feed patterns: how fast the feed learns, top topic per day, sessions, rabbit holes, late night,
  skips by topic.
- Privacy tab: mic/camera use log and per-app background data.
- Encrypted CI signing key so updates install over each other.

## 0.3.0 — 16 Dec 2026
- Detection tuned with a device capture: real creators, captions, songs, "AI content", ads by
  "Ad"/"Sponsored" badge; YouTube Shorts no longer triggered by search/camera; YouTube Live;
  affiliate product tags.
- Android 16-style UI: bottom navigation, large title, Today / 7 days toggle, hero cards.

## 0.2.0 — 16 Dec 2026
- Reels & Shorts tracking with an Accessibility service: reels count, time per reel, creators,
  hashtags, topics, ads by type, capture mode.

## 0.1.0 — 16 Dec 2026
- Media log (what played, in which app, for how long), per-app screen time, stats screen.
