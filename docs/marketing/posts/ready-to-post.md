# Audiofy: ready-to-post launch content

Copy, paste, post. Every link has its own tracking tag (`utm_source`), so Google Analytics shows which post brought each visitor and download. **Always link to the website, not the APK**, except in chats where people are already on their phone.

Base link: `https://dipesh-as-ai.github.io/Audiofy/`

| Where | Link to use |
|---|---|
| Reddit | `https://dipesh-as-ai.github.io/Audiofy/?utm_source=reddit&utm_medium=post&utm_campaign=launch` |
| X / Threads | `https://dipesh-as-ai.github.io/Audiofy/?utm_source=x&utm_medium=social&utm_campaign=launch` |
| Instagram bio | `https://dipesh-as-ai.github.io/Audiofy/?utm_source=instagram&utm_medium=bio&utm_campaign=launch` |
| YouTube Shorts / description | `https://dipesh-as-ai.github.io/Audiofy/?utm_source=youtube&utm_medium=video&utm_campaign=launch` |
| TikTok / Moj / Josh bio | `https://dipesh-as-ai.github.io/Audiofy/?utm_source=shortvideo&utm_medium=bio&utm_campaign=launch` |
| WhatsApp / Telegram | `https://dipesh-as-ai.github.io/Audiofy/?utm_source=chat&utm_medium=share&utm_campaign=launch` |
| Discord | `https://dipesh-as-ai.github.io/Audiofy/?utm_source=discord&utm_medium=post&utm_campaign=launch` |
| Product Hunt / AlternativeTo | `https://dipesh-as-ai.github.io/Audiofy/?utm_source=directory&utm_medium=listing&utm_campaign=launch` |

**Before posting anywhere:** read that community's self-promotion rules. Post as the developer, say you built it, and reply to every comment within a day. Never ask friends to upvote, and never post the same text in many places at once (Reddit flags that as spam).

---

## Reddit

### r/androidapps (use the "Dev" flair; they allow developer posts)
**Title:** I built a free offline music player that saves songs and playlists with lyrics. No ads, no account

**Body:**
> Hey all, I made Audiofy because my music kept dying in the metro and on flights.
>
> What it does:
> - Search a song, or paste a playlist or album link, and it saves everything to your phone with cover art
> - Synced lyrics that scroll with the song (they even stay in time on sped-up/Nightcore versions)
> - Your own playlists, 5 themes (including a white one), equalizer, sleep timer
> - Picks up the music already on your phone
>
> It's free, with no ads, no account and no trackers. It isn't on the Play Store yet, so it's a direct APK, signed, with checksums on the releases page.
>
> Site: [link]
>
> I'm a solo dev and the next update comes from feedback, so tell me what's broken or missing. There's a feedback button in Settings.

### r/Android (only in the weekly "app showcase" or self-promotion thread, never as its own post)
> **Audiofy** (free, no ads). An offline music player for Android. Search or paste a playlist link, it saves songs with covers and synced lyrics so they play with no signal. 5 themes, playlists, equalizer. Feedback welcome: [link]

### r/sideloaded / r/apks (check the rules first; some only allow open-source apps)
**Title:** [APP] Audiofy: offline music with synced lyrics, free, signed APK + checksums
Use the r/androidapps body and add the SHA-256 from the release notes.

### Student and city subs (r/Indian_Academia, r/JEENEETards, r/mumbai, r/bangalore …)
Only where self-promotion is allowed (look for a weekly promo thread). Lead with the problem:
> Metro/college Wi-Fi killing your music? I made a free app that saves your playlists offline with lyrics. No ads, no login. Would love feedback from people who actually commute: [link]

---

## X / Threads: build-in-public thread

1/ I built a free Android music app because my music kept stopping every time the train went underground. Here's what I learned shipping it solo 🧵
2/ The idea: paste any playlist link, and every song saves to your phone with cover art and lyrics. Airplane mode, tunnel, flight: still playing.
3/ The hardest bug: after reinstalling, every song lost its cover. Covers were stored in app-private storage, which Android wipes. Fix: read the cover embedded in each file and re-fetch the rest.
4/ The detail I'm proudest of: synced lyrics on Nightcore/sped-up songs. The lyric timings get stretched to match the faster song, so the words still land on the beat.
5/ No ads, no account, no trackers. Feedback only leaves your phone when you tap Send.
6/ It's free. Android only for now: [link]. Tell me what to build next 👇

## Instagram / TikTok / YouTube Shorts: captions (pair with the video scripts in launch-kit.md)
- "Airplane mode on. Music still playing. 🎧 Free app, link in bio."
- "Paste one link → your whole playlist saves offline. With lyrics. Free, no ads."
- "POV: the metro goes underground and your music doesn't stop."
- "Students: stop burning data on music. Free offline player, link in bio."

Hashtags (mix 5-8): `#androidapps #musicapp #offlinemusic #lyrics #studentlife #metro #techtok #androidtips #freeapps`

## WhatsApp / Telegram (friends, college groups, ask admins first in big groups)
> Found a free app that saves your playlists offline with lyrics: no ads, no login. Works great on the metro/flights. Android only: [link]
> (It's not on Play Store, so just allow "install from this source" once.)

## Discord (music, college and Android servers with a #self-promo channel)
> 🎧 **Audiofy**: free offline music player for Android. Paste a playlist link → songs save with covers + synced lyrics. 5 themes, no ads, no account. Built it solo, feedback very welcome → [link]

---

## Directories and listings

### Product Hunt
- **Name:** Audiofy
- **Tagline (60 chars):** Your music, no signal needed. Free offline player for Android
- **Description:** Search any song or paste a playlist link. Audiofy saves it to your phone with cover art and synced lyrics, so it plays anywhere: metro, flight, dead zone. Five themes, playlists, equalizer. Free, no ads, no account, no trackers.
- **First comment:** the X thread's story (why I built it + the cover bug + Nightcore lyrics), ending with "what should I build next?"
- **Launch day:** a Tuesday–Thursday, 12:01 AM Pacific (12:31 PM IST). Reply to every comment all day.

### AlternativeTo
List Audiofy as an alternative to popular offline music players. Description = the Product Hunt description. Category: Music players, Android.

### APK directories (more discovery and backlinks)
Submit only where you can upload your own signed APK and keep it updated: e.g. APKMirror-style developer uploads, Uptodown developer console, F-Droid-style repos (open-source only). Always link back to the website.

### Small YouTubers and blogs (5-10 per week)
**Subject:** Free offline music app for your Android roundup?
> Hi [name], I liked your video on [their video]. I built Audiofy, a free Android music player that saves songs and playlists offline with synced lyrics: no ads, no account. Here's a 20-second demo: [video link]. Happy to answer anything or add a feature your viewers ask for. Site: [link]

---

## Share-a-playlist hooks (1.2.0+)

Every shared playlist is also an invite: the link shows the song list and a free download button to anyone who doesn't have Audiofy yet.

- Video: "I sent my gym playlist to my friend. He tapped one link and had all 40 songs offline." (screen-record: Share → WhatsApp → friend's phone → Download all)
- Post: "Make a playlist in Audiofy, tap Share, drop the link in your group chat. Everyone gets the same songs offline in one tap."
- Ask in Discussions / Reddit comments: "Share your best road-trip playlist link below 👇" (user-generated playlists = free content + invites)
