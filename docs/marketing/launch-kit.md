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

## 4. Launch plan: first 30 days

**Main link everywhere:** the website, `https://dipesh-as-ai.github.io/Audiofy/`, with a `utm_source` tag per channel. All post copy and tagged links are in [posts/ready-to-post.md](posts/ready-to-post.md).

### Before posting (day 0)
- [ ] Google Form connected in the app, and GA4 ID added to the website (see "Measure" below)
- [ ] Release v1.1.0, which has in-app feedback and update checks, so every new user can report bugs and gets fixes
- [ ] Install-tested on 2-3 phones (one Samsung: strictest "unknown apps" prompts)
- [ ] Same handle on Instagram, YouTube, X and Threads; website link in every bio

### Calendar
| Days | Do this | Why |
|---|---|---|
| 1-2 | Share with 20-30 friends and college/WhatsApp groups (chat link). Ask for honest reviews in the app. | First reviews + first bugs, before strangers see it |
| 3 | r/androidapps "Dev" post | Highest-intent Android audience |
| 3-30 | 1 short video per day (scripts in §3), rotating hooks from §2 | Main growth engine; ~1 in 20 videos breaks out |
| 5 | X/Threads build-in-public thread | Developers share, and reach compounds |
| 7 | **Review loop #1** (below), then ship a fix update | Users see you listen |
| 8 | r/Android showcase thread + 2 student/city subs with promo threads | Commuters and students are the core audience |
| 10 | AlternativeTo listing, 1-2 APK directories | Permanent search traffic |
| 12 | Discord music, Android and college servers (#self-promo only) | Small but loyal |
| 14 | **Review loop #2**, then update + changelog video | |
| 15-21 | Email 5-10 small Android YouTubers/bloggers per week | One mid-size video can be 1,000+ installs |
| 21 | **Review loop #3** | |
| 22-24 | Product Hunt launch (Tue-Thu) | Spike + backlinks |
| 28 | **Review loop #4** + month-1 report | Decide which 2 channels to double down on |

## 5. Measure: what is working

Three sources, all free:

| What | Where | How often |
|---|---|---|
| Website visitors and **download clicks per channel** | Google Analytics 4 → Reports → Acquisition → Traffic acquisition (session source = your `utm_source`); Events → `download_click` | Daily glance, weekly scorecard |
| **Actual APK downloads** per version, stars, GitHub visitors and referrers | `metrics/README.md` in the repo, updated daily by the "Growth metrics" GitHub Action (history in `metrics/*.csv`) | Weekly |
| **Reviews, ratings, bugs, crash reports** | The Google Form's response sheet + GitHub Issues/Discussions | Every 2-3 days |
| Short-video 3-second retention | Each platform's analytics | Per video |

### Weekly scorecard (copy into a note every Sunday)
| Week | Site visitors | Download clicks | APK downloads (Δ) | Reviews | Avg rating | Top channel | Top complaint |
|---|---|---|---|---|---|---|---|
| 1 | | | | | | | |

Targets for month 1: 1,000 APK downloads, 50 reviews, average rating 4.2+, under 1 crash report per 100 downloads.

### Review loop (weekly, 30 minutes)
1. Read every new Form response, Issue and Discussion. Tag each one: bug, idea, praise or confusion.
2. Pick the **top 3** by how many people hit them. Crashes always come first.
3. Fix them, bump the version, publish a release. The in-app Update banner tells existing users.
4. Reply to every Issue/Discussion you fixed with "Fixed in vX, thank you!", and post a 15-second changelog video ("You asked, we fixed it").
5. Note the most repeated praise and use it as next week's hook.

## 6. Guardrails (protect the launch)

- **No fake reviews, fake download counts or bot engagement.** Platforms ban for it, and it kills trust when found.
- **Don't claim it's "legal music" or "free music".** Claim what's true: *the app* is free, no ads, no account, and it works offline. The website footer says to download only content you have the right to.
- **Expect "Play Protect" warnings** on some phones for any app from outside the Play Store. The FAQ and pinned comments should say this up front, with the checksum as proof.
- **Answer the safety question proactively.** Sideloaders worry about malware. The no-trackers, minimal-permissions and checksum story is a marketing asset, so use it.
