# Audiofy Security Report (2026-11-28)

Companion to [the codebase audit](2026-11-28-codebase-audit.md).
**Checks run:**
- manual source review (WebView, intents, storage/paths, network, downloads, exported components, logging)
- Android Lint (`lintRelease`)
- OSV vulnerability lookup across all 156 resolved release runtime dependencies
- inspection of the merged release manifest and permissions in the built APK (`aapt2 dump`)

## Fixed

| ID | Severity | Finding | Fix | Verified by |
|----|----------|---------|-----|-------------|
| S3 | Medium | The `AudiofyBridge` JavaScript interface was injected into **every** page the in-app browser loaded (exportify.net, any followed link). Any of those pages could call `onLikedComplete(...)` and push arbitrary track lists (with arbitrary cover URLs) into the import flow. | Every bridge method is now ignored unless the main frame is `https://*.spotify.com` (`isTrustedBridgeOrigin`: rejects lookalike hosts, `user@host` tricks, `http`, `file`, `javascript`). The liked-songs payload is size-capped (8M chars) and must be a JSON array. | New unit tests in `SpotifyWebExplorerAuthTest` (13 hostile/valid URL cases + payload cases) |
| S4 | Low | WebView `MIXED_CONTENT_COMPATIBILITY_MODE` allowed http sub-resources on https pages. | `MIXED_CONTENT_NEVER_ALLOW`. | Code |
| S1 | Medium | `usesCleartextTraffic="true"` for the whole app. | Cleartext disabled. `res/xml/network_security_config.xml` trusts system CAs only. Every endpoint the app uses was confirmed to be https. | Release manifest dump |
| S2 | Medium | `allowBackup="true"`, while the user-entered **Spotify Client Secret** sits in plain SharedPreferences. It could leave the device via cloud backup or `adb backup`. | `allowBackup="false"` plus `data_extraction_rules.xml`, which excludes prefs, databases and files from cloud backup and device-to-device transfer on Android 12+. | Release manifest dump |
| S5 | Medium | Release builds weren't minified or obfuscated and had no signing config. | R8 + resource shrinking on, and `isDebuggable = false`. Signing reads a git-ignored `android/keystore.properties`. Keep rules cover `@JavascriptInterface`, NewPipe/Rhino, jaudiotagger and kotlinx.serialization. `Log.d/v` calls are stripped. APK went from 24 MB (debug) to 3.8 MB. | `assembleRelease` |
| S6 | Low | Downloads had no size limits, so a malicious stream or cover URL could fill storage or memory. | Audio is capped at 1 GB per track (both the header check and the streaming counter). Cover art is capped at 10 MB. | Code |
| S7 | Low | Advisory GHSA-xxph-c9ww-hj94 in Guava 32.1.3 (transitive via Media3). Not reachable: the app never deserializes Java-serialized Guava collections. | Pinned `guava:33.7.2-android` with a dependency constraint. | `dependencyInsight` + OSV re-check |

## Reviewed: no issue found

- **Incoming share/VIEW intents** (`MainActivity.extractSpotifyIntent`): only Spotify or YouTube text is accepted. Fetch URLs are rebuilt from regex-parsed alphanumeric IDs (`https://open.spotify.com/embed/<type>/<id>`), so a crafted intent can't make the app request arbitrary hosts.
- **Path traversal:** every user/remote-supplied name goes through `MediaStoreWriter.cleanFilename` (strips `\ / * ? : " < > |`, trims trailing dots), and that includes playlist folders, track files, artwork and lyrics cache keys. `..` collapses to `untitled`.
- **XML parsing** (`ExploreDiscoveryClient`) already sets `disallow-doctype-decl`, so XXE is blocked.
- **Secrets in source:** none. The Spotify credentials are user-supplied at runtime, and no API keys ship in the APK.
- **Logging:** no tokens, cookies or credentials are logged. Spotify's web bearer token stays inside the page's JS context and never crosses the bridge.
- **PendingIntents:** all use `FLAG_IMMUTABLE`.
- **`Scrapper/` Python:** `subprocess.run` uses list args with no shell. Dev-only.

## Accepted residual risk

| ID | Risk | Why accepted / mitigation |
|----|------|---------------------------|
| R1 | `addJavascriptInterface` is also visible to **iframes** inside a trusted Spotify page. The origin gate checks the main frame. | Payloads only open an import **preview** the user must confirm. The full fix is migrating to `WebViewCompat.addWebMessageListener` with an origin allow-list (needs `androidx.webkit`). It's on the backlog. |
| R2 | The in-app browser asks users to sign in to Spotify inside Audiofy's WebView. Technically, the app could read what's typed. | It doesn't, and the code is auditable. Say this honestly on the landing page FAQ ("we never see your password; sign-in is optional; you can import by link instead"). |
| R3 | `AudiofyMediaService` is exported, as Media3 requires for Bluetooth, Android Auto and lock-screen controllers. Any app can send play/pause. | Standard for music apps. It exposes no data beyond now-playing metadata. |
| R4 | Spotify Client Secret is stored unencrypted in app-private SharedPreferences. | It's app-sandboxed and now excluded from backups. Jetpack Security Crypto is deprecated, so the remaining step would be an Android Keystore-wrapped value. Low value for a user's own free developer key. |
| R5 | MobSF dynamic/static scan not run (Docker isn't installed on this machine). | It's covered by the manifest/permission dump, Lint and the manual review. To run it later: `docker run -p 8000:8000 opensecurity/mobile-security-framework-mobsf`, then upload the signed APK. |

## Results
- Unit tests: **36/36 passing** (2 new security tests).
- `lintRelease`: **0 errors**. 54 warnings, mostly outdated dependencies. The remaining `DataExtractionRules` warning is moot because `allowBackup="false"` covers Android < 12.
- OSV: **0 open advisories** after the Guava pin (156 dependencies checked).
- Release APK manifest: `allowBackup=false`, `usesCleartextTraffic=false`, network security config present, not debuggable.

## Still needed before public launch
1. A release keystore (see Phase 3) and a **signed** APK.
2. An on-device smoke test of the minified build: search → import playlist → download → offline play → lyrics → EQ → Spotify sign-in sheet → liked-songs import. R8 problems only show up at runtime.
