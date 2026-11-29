# Audiofy Codebase Audit (2026-11-28)

**Scope:** `android/` (55 Kotlin files, ~17k lines) at commit `392392c` plus `Scrapper/*.py` (dev-only scripts, not shipped in the APK).
**Method:** manual review by layer (importer, explore clients, storage, playback, UI/ViewModel, DI), Android Lint (`lintDebug`), and the existing unit test suite.
**Baseline:** 34/34 unit tests passing; Lint 0 errors / 73 warnings (57 are outdated dependencies).

## Fixed in this pass

| ID | Severity | Finding | Fix |
|----|----------|---------|-----|
| A1 | High | `PlaybackController` (singleton) connected to the media service once and never reconnected. `AudiofyMediaService.onTaskRemoved` calls `stopSelf()`, so after a swipe-away or a system kill in a surviving process, every play/pause/next silently did nothing until the app process restarted. | Added a `MediaController.Listener.onDisconnected` hook that drops the stale controller, plus `liveController()`. All control paths reconnect on demand, and `playQueue` buffers the request until the connection is up. |
| A2 | High (for public release) | Room used `fallbackToDestructiveMigration()` with `exportSchema = false`. The first schema bump in any update would wipe every user's playlists, history and library index. | `exportSchema = true` (schemas in `app/schemas/`). Destructive fallback is now limited to the pre-release v1 schema and downgrades. **Every future version bump needs an explicit `Migration`.** |
| A3 | Medium | `DownloadProcessor.processJob` caught `Throwable`, which included coroutine cancellation. Stopping the download service marked in-flight jobs FAILED and swallowed the cancellation. | Rethrow `CancellationException`. Interrupted jobs are re-queued by `resetInterruptedJobs()` on the next start. |
| A4 | Medium | `MediaStoreWriter` left an orphaned `IS_PENDING` MediaStore row (and a partial file) if the copy failed. | On failure, delete the inserted row and rethrow. |
| A5 | Medium | Race in `AudiofyDownloadService`: an import queued while the drain loop was finishing could be stranded, because `stopSelf()` killed the service right after the new start. | Track `lastStartId`. On drain completion, `stopSelfResult(lastStartId)`; if a newer start arrived, drain again. `ensureQueueDrainRunning` is synchronized. |
| A6 | Low (positioning) | User-visible notifications said "Importing Spotify Music". | Neutral copy: "Downloading music (x/y)". |
| A7 | **Critical** (found on device, 2026-11-29) | Random force-closes in **all** builds, including while the app was in the background: `IllegalArgumentException: mediaMetadata must specify isBrowsable` in `onGetRoot`. `AudiofyMediaService.onGetLibraryRoot` returned a root `MediaItem` with no metadata, so whenever the lock screen, Bluetooth, Android Auto or the OEM's media controls connected to the media library, Media3 threw and the process died. Found in the phone's crash history (`dumpsys dropbox`), 9 occurrences. | The root item now declares `isBrowsable=true` and `isPlayable=false`, with a title and folder type (`buildLibraryRootItem()`). Regression test: `MediaLibraryRootTest`. |
| A8 | **Critical** (release only) | The shrunk release build crashed on every launch with `CompositionLocal LocalLifecycleOwner not present`: a known bug in AndroidX Lifecycle 2.8.0–2.8.2 combined with Compose 1.6 under R8. | Lifecycle upgraded to 2.8.7 (`gradle/libs.versions.toml`). Verified with 20/20 cold starts on a Redmi 12 5G (Android 15). |

## Backlog (not fixed; recommended)

| ID | Severity | Finding | Recommendation |
|----|----------|---------|----------------|
| B1 | Medium | Android toolchain and libraries are from mid-2024 (AGP 8.3.2, Kotlin 1.9.24, Compose BOM 2024.06, Media3 1.3.1); Lint flags 57 outdated dependencies. NewPipeExtractor is already current (v0.27.1, released 2026-11-10). | Watch NewPipeExtractor releases closely, since YouTube changes break older versions and that's the core feature. Upgrade AGP/Kotlin/Compose/Media3 together in a separate change with a full regression pass. |
| B2 | Medium | `ImportDownloadWorker` is never enqueued (dead code). If it were used, starting a foreground service from a background worker throws `ForegroundServiceStartNotAllowedException` on Android 12+. | Delete it, or use `setForeground()` inside the worker. |
| B3 | Low | Dedup by `findByArtistAndTitle` can treat a live or remix version as already downloaded. | Include duration tolerance in the match. |
| B4 | Low | `importLikedSongsFromFileUri` reads the whole picked file into memory with no size limit. | Cap at ~20 MB, with a friendly error. |
| B5 | Low | Lint `ObsoleteSdkInt` (3), `MonochromeLauncherIcon` (2), and `ApplySharedPref`. | Cosmetic cleanup. |
| B6 | Info | `Scrapper/` uses `subprocess.run` with list args (no shell), so there's no injection risk. Dev tooling only. | Keep it out of release artifacts. |

## Verification
- `./gradlew testDebugUnitTest`: 34 tests, 0 failures, after the fixes.
- A1 and A5 are lifecycle fixes and need on-device checks (see the Phase 3 smoke test):
  - swipe the app away while playing, reopen it, press play → playback resumes;
  - start a second import right as the first finishes → both complete.
