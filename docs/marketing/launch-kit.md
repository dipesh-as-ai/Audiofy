# Audiofy Launch Kit

**Goal for the first 30 days:** get the first 1,000 installs and learn which hook converts.
**Positioning rule (non-negotiable):** brand-neutral. Never name, show, or color-match any streaming service in posts, thumbnails or ads (no logos, no green, no screenshots of other apps). Show *Audiofy's* UI and the outcome: music playing with no signal. That keeps the site, the APK and your accounts safe from takedowns.

---

## 1. Positioning in one line

> **Search any song or paste any playlist link. Audiofy downloads every track so you can listen anywhere, even with zero signal. Free, no account, no ads.**

**Who it's for (in order of priority):**
1. **Commuters and students** on patchy mobile data (subway, bus, campus dead zones).
2. **Travelers**: flights, road trips, roaming.
3. **Data-budget users** in markets where mobile data is expensive. Big Android share, so this is the biggest volume opportunity.
4. **Gym-goers and runners** who want music without their phone fighting the signal.

**The problem we solve, in their words:** "My music stops when the signal dies." "I can't afford another subscription." "Buffering on the train is the worst."

---

## 2. Hooks (first 1–2 seconds of a video / first line of a post)

Pattern-interrupt openers. Each pairs with a 5–8 s screen recording of Audiofy downloading a playlist, then airplane mode on, then music still playing.

1. "Turn on airplane mode. Watch my music keep playing."
2. "I paste one link and my whole playlist downloads. Watch."
3. "42 songs. One tap. Zero data."
4. "Stop paying to listen offline."
5. "POV: the train goes underground and your music *doesn't* stop."
6. "This app has no ads, no login, no subscription. I checked."
7. "The music app I install on every friend's Android."
8. "How I fly 10 hours without paying for in-flight Wi-Fi."
9. "Your playlist, but it works in a tunnel."
10. "Android users, you've been sleeping on this."
11. "I deleted my data plan add-on because of this app."
12. "Paste link → tap download → done. That's the whole tutorial."
13. "The gym has no signal. My playlist doesn't care."
14. "Rate my offline library: 600 songs, 0 MB of data used today."
15. "Things Android can do that iPhone can't, part 1."
16. "Road trip prep in 30 seconds."
17. "Synced lyrics. Offline. On a plane." (show the lyrics screen)
18. "Students: stop burning your data on music."
19. "I timed it: a 40-song playlist ready before my coffee."
20. "Free. No account. No ads. What's the catch? There isn't one."

**Testing method:** post 3 hooks per day for 7 days with the same demo footage. Keep the 2 with the best 3-second retention, then iterate on those.

---

## 3. Short-form video scripts (15–30 s)

**A: "Airplane mode test" (strongest demo)**
- 0–2 s: Phone in hand, toggle airplane mode ON. Text: *"No signal."*
- 2–6 s: Hit play. Music plays. Text: *"Still playing."*
- 6–14 s: Cut to: paste a playlist link → tap Download → progress bars filling 4 at once.
- 14–20 s: Lock screen with controls, then synced lyrics scrolling.
- 20–25 s: End card: logo + *"Audiofy (free) · link in bio"*.

**B: "The commute"**
- 0–3 s: POV walking into a subway. Text: *"The part of my commute with no signal…"*
- 3–8 s: Phone shows no bars. Music keeps going.
- 8–18 s: "Here's how": search a song → download → appears in library.
- 18–24 s: *"Free on Android. Link in bio."*

**C: "No catch" talking head**
- 0–3 s: *"An app that downloads your playlists for offline, free, with no ads and no account. Here's the catch."*
- 3–15 s: Screen record of the app plus the install steps (download APK → allow install → open).
- 15–22 s: *"There isn't one. It's just a good app. Link's in my bio."*

**Production notes:**
- Record the real app on a real phone. Vertical 9:16, captions burned in, music from your own downloaded library.
- Don't show other apps' UIs or logos in frame.
- Pin a comment with install steps, since sideloading is the #1 drop-off point.

---

## 4. Launch channels (week by week)

### Week 0: Before posting anywhere
- [ ] Signed release APK published as a **GitHub Release**, with its SHA-256 in the release notes. The direct download link always serves the newest version: `https://github.com/dipesh-as-ai/Audiofy/releases/latest/download/Audiofy.apk`
- [ ] Install-tested on 3+ different Android phones (including a Samsung, which has the strictest "unknown apps" prompts).
- [ ] Create @audiofy-style handles on TikTok, Instagram, YouTube Shorts and X (same name everywhere).

### Week 1: Short-form video (main engine)
- 2–3 videos per day across TikTok / Reels / Shorts, rotating hooks from §2.
- Link in bio goes to the GitHub releases page (`https://github.com/dipesh-as-ai/Audiofy/releases/latest`), which shows the notes and install steps. Use the direct `.apk` link only where people are already on their phone.

### Week 2: Communities
Read each community's self-promotion rules first. Post as the developer, be transparent, and reply to every comment.
- **Reddit:** r/androidapps, r/AndroidApps-style app showcases, r/sideloaded, and travel/commuter/student subs only where self-promo is allowed. Use a "I built X because Y" framing, with a GIF of the airplane-mode test.
- **Telegram / Discord** Android app channels and student servers (ask the admins first).
- **X / Threads:** a build-in-public thread: "I built a free offline music app for Android. Here's what I learned."

### Week 3: Directories and press
- Submit to free-app roundups and Android app directories that accept APKs (APKPure-style, Uptodown-style). Each listing is extra discovery and backlinks.
- Product Hunt-style launch: tagline "Every song. Offline. In seconds.", first comment telling the "why" story.
- Pitch 5–10 small Android/tech YouTubers and bloggers with a 1-paragraph email + 20 s demo video.

### Ongoing
- Ship an update every 2–3 weeks and post a changelog video ("Audiofy v1.1: sleep timer fades smoother…"). Updates give you a reason to post.

---

## 5. What to measure

| Metric | Where | Target (month 1) |
|--------|-------|------------------|
| APK downloads | GitHub Release asset `download_count` (`gh release view --json assets`) | 1,000 |
| Repo visitors & referrers | GitHub → Insights → Traffic (last 14 days) | double down on the best channel |
| Link clicks per channel | the bio-link tool you use, or one tagged link per channel | shows which platform sells |
| Video 3-s retention | TikTok/IG analytics | ≥ 60% means the hook works |

GitHub Releases has no bandwidth bill for public repos, so there's no download cap to watch.

---

## 6. Guardrails (protect the launch)

- **No fake reviews, fake download counts or bot engagement.** Platforms ban for it, and it kills trust when found.
- **Don't claim it's "legal music" or "free music".** Claim what's true: *the app* is free, no ads, no account, and it works offline. The site footer already says to download only content you have the right to.
- **Expect "Play Protect" warnings** on some phones for any app from outside the Play Store. The FAQ and pinned comments should say this up front, with the checksum as proof.
- **Answer the safety question proactively.** Sideloaders worry about malware. The no-trackers, minimal-permissions and checksum story is a marketing asset, so use it.
