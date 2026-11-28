"""
Dedicated YouTube Song & Playlist Extractor.
Extracts song audio streams (M4A / MP3 / MP4 fallback), high-resolution thumbnails,
and full playlists/mixes with concurrent fast downloading.
"""

import os
import re
import json
import urllib.parse
from concurrent.futures import ThreadPoolExecutor, as_completed
from typing import Optional, List, Dict, Any, Callable
import yt_dlp

USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/124.0.0.0 Safari/537.36"
)


def _fallback_clean_filename(text: str) -> str:
    if not text:
        return "untitled"
    cleaned = re.sub(r'[\\/*?:"<>|]', "", text)
    cleaned = re.sub(r"\s+", " ", cleaned).strip().rstrip(". ")
    return cleaned[:180] or "untitled"


try:
    from .base import BaseExtractor, USER_AGENT as BASE_UA, clean_filename, BlockedError
    USER_AGENT = BASE_UA
except ImportError:
    try:
        from base import BaseExtractor, USER_AGENT as BASE_UA, clean_filename, BlockedError
        USER_AGENT = BASE_UA
    except ImportError:
        class BaseExtractor:
            pass

        class BlockedError(RuntimeError):
            pass

        clean_filename = _fallback_clean_filename


class YouTubeExtractor(BaseExtractor):
    """
    Audio-focused YouTube Song & Playlist Extractor for Audiofy.
    Features:
    - Extracts only song audio metadata, highest-res thumbnail, and M4A/MP3/MP4-audio fallback streams.
    - Full Playlist & Mix Scraping (Mix / Radio RD playlists, Album playlists, Custom PL playlists).
    - Concurrent playlist downloading for fast UX.
    """

    portal_id = "youtube"
    portal_name = "YouTube Audio"
    badge_color = "#8B5CF6"
    sample_url = "https://www.youtube.com/watch?v=cNBjBfH8E1k&list=RDcNBjBfH8E1k&start_radio=1&rv=WGdoaRVOm8o"
    categories = [
        {"name": "Nightcore Replay Mix", "url": "https://www.youtube.com/watch?v=cNBjBfH8E1k&list=RDcNBjBfH8E1k&start_radio=1"},
        {"name": "Music", "url": "https://www.youtube.com/feed/music"},
        {"name": "Trending", "url": "https://www.youtube.com/feed/trending"},
    ]

    def is_platform_url(self, url: str) -> bool:
        try:
            host = (urllib.parse.urlparse(url or "").hostname or "").lower().rstrip(".")
        except Exception:
            return False
        return host in {
            "youtube.com",
            "www.youtube.com",
            "m.youtube.com",
            "music.youtube.com",
            "youtu.be",
        } or host.endswith(".youtube.com")

    def is_catalog_url(self, url: str) -> bool:
        u = (url or "").lower().strip()
        if not self.is_platform_url(u):
            return False

        if re.search(r"[?&]v=[a-zA-Z0-9_-]{11}", u):
            return False
        if "/shorts/" in u or "youtu.be/" in u:
            return False

        if "/playlist" in u or "list=" in u:
            return True
        return any(k in u for k in ["/channel/", "/c/", "/@", "/results", "/feed/"])

    def extract_playlist_id(self, url: str) -> Optional[str]:
        m = re.search(r"[?&]list=([a-zA-Z0-9_-]+)", url or "")
        return m.group(1) if m else None

    def normalize_url(self, url: str) -> str:
        """Normalizes youtu.be, /shorts/, music.youtube.com, and /watch?v= into a canonical watch URL."""
        u = (url or "").strip()
        m_short = re.search(r"youtu\.be/([a-zA-Z0-9_-]{11})", u)
        if m_short:
            return f"https://www.youtube.com/watch?v={m_short.group(1)}"

        m_shorts = re.search(r"/shorts/([a-zA-Z0-9_-]{11})", u)
        if m_shorts:
            return f"https://www.youtube.com/watch?v={m_shorts.group(1)}"

        m_watch = re.search(r"[?&]v=([a-zA-Z0-9_-]{11})", u)
        if m_watch:
            return f"https://www.youtube.com/watch?v={m_watch.group(1)}"

        return u

    @staticmethod
    def _apply_cookies(opts: dict) -> None:
        cookies_candidates = [
            os.environ.get("YTDLP_COOKIES_FILE"),
            os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "youtube_cookies.txt"),
            os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "cookies.txt"),
            os.path.join(os.getcwd(), "youtube_cookies.txt"),
            os.path.join(os.getcwd(), "cookies.txt"),
        ]
        cookie_path = next((p for p in cookies_candidates if p and os.path.isfile(p)), None)
        if cookie_path:
            opts["cookiefile"] = cookie_path
        elif os.environ.get("YTDLP_COOKIES_FROM_BROWSER"):
            opts["cookiesfrombrowser"] = (os.environ["YTDLP_COOKIES_FROM_BROWSER"], None, None, None)

    def extract_song(self, url: str) -> dict:
        """
        Extracts only song audio metadata, high-resolution thumbnail,
        and audio-first formats (M4A primary -> highest progressive MP4 fallback).
        """
        clean_url = self.normalize_url(url)
        playlist_id = self.extract_playlist_id(url)

        base_opts = {
            "quiet": True,
            "no_warnings": True,
            "skip_download": True,
            "noplaylist": True,
            "extract_flat": False,
        }
        self._apply_cookies(base_opts)

        info = None
        last_err = None
        for clients in (["android_vr"], ["android_testsuite"], ["ios"], ["tv"], ["mweb"], ["web"]):
            ydl_opts = {
                **base_opts,
                "extractor_args": {"youtube": {"player_client": clients}},
            }
            try:
                with yt_dlp.YoutubeDL(ydl_opts) as ydl:
                    info = ydl.extract_info(clean_url, download=False)
                if info and info.get("formats"):
                    break
            except Exception as e:
                last_err = e
                msg_l = str(e).lower()
                if "confirm you" in msg_l or "not a bot" in msg_l:
                    continue

        if not info or not info.get("formats"):
            err_s = str(last_err or "No formats extracted")
            if "not a bot" in err_s.lower() or "confirm you" in err_s.lower():
                raise BlockedError(
                    "YouTube requested bot verification for this IP. Place exported cookies in youtube_cookies.txt or retry later."
                )
            raise RuntimeError(f"YouTube song extraction error: {err_s}")

        raw_title = info.get("track") or info.get("title") or "YouTube Song"
        title = clean_filename(raw_title)
        artist = info.get("artist") or info.get("uploader") or info.get("channel") or "YouTube"
        duration = info.get("duration") or 0
        video_id = info.get("id")
        thumbnail = (
            f"https://i.ytimg.com/vi/{video_id}/maxresdefault.jpg"
            if video_id
            else (info.get("thumbnail") or "")
        )

        raw_formats = info.get("formats") or []
        audio_m4a = [
            f for f in raw_formats
            if f.get("vcodec") == "none" and f.get("ext") == "m4a" and f.get("url")
        ]
        audio_m4a.sort(key=lambda f: f.get("abr") or f.get("tbr") or 0, reverse=True)

        prog_mp4 = [
            f for f in raw_formats
            if f.get("vcodec") != "none" and f.get("acodec") != "none" and f.get("ext") == "mp4" and f.get("url")
        ]
        prog_mp4.sort(key=lambda f: (f.get("tbr") or 0, f.get("height") or 0), reverse=True)

        formats = []
        if audio_m4a:
            best_m4a = audio_m4a[0]
            abr = round(best_m4a.get("abr") or best_m4a.get("tbr") or 128)
            formats.append({
                "format_id": str(best_m4a.get("format_id", "m4a")),
                "ext": "m4a",
                "resolution": f"M4A Audio ({abr} kbps)",
                "stream_url": best_m4a["url"],
            })
        if prog_mp4:
            best_mp4 = prog_mp4[0]
            h = best_mp4.get("height") or 360
            formats.append({
                "format_id": str(best_mp4.get("format_id", "mp4")),
                "ext": "mp4",
                "resolution": f"MP4 Fallback ({h}p)",
                "stream_url": best_mp4["url"],
            })

        best_stream = formats[0]["stream_url"] if formats else clean_url
        res_data = {
            "id": video_id,
            "title": title,
            "artist": artist,
            "thumbnail": thumbnail,
            "duration": duration,
            "stream_url": best_stream,
            "watch_url": clean_url,
            "original_url": url,
            "http_headers": {"User-Agent": USER_AGENT},
            "formats": formats,
            "source": "YouTube Audio (M4A / MP4 Fallback)",
            "download_subfolder": "Audiofy",
        }
        if playlist_id:
            res_data["has_playlist"] = True
            res_data["playlist_id"] = playlist_id
            res_data["playlist_url"] = f"https://www.youtube.com/playlist?list={playlist_id}"
        return res_data

    # Backward-compatible alias
    def extract_video(self, url: str) -> dict:
        return self.extract_song(url)

    def scrape_playlist(self, url: str, limit: Optional[int] = None) -> dict:
        """Extracts songs & thumbnails from a YouTube playlist or mix."""
        ydl_opts = {
            "quiet": True,
            "no_warnings": True,
            "skip_download": True,
            "extract_flat": True,
            "extractor_args": {"youtube": {"player_client": ["android_vr", "android_testsuite", "tv", "web"]}},
        }
        self._apply_cookies(ydl_opts)
        if limit:
            ydl_opts["playlist_items"] = f"1:{limit}"

        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            info = ydl.extract_info(url, download=False)

        playlist_title = info.get("title") or "YouTube Playlist"
        clean_title = clean_filename(playlist_title)
        entries = info.get("entries") or []

        items = []
        for idx, entry in enumerate(entries, 1):
            if not entry:
                continue
            entry_id = entry.get("id")
            title = entry.get("title") or f"Song {idx}"
            entry_url = f"https://www.youtube.com/watch?v={entry_id}" if entry_id else entry.get("url")
            if not entry_url:
                continue
            dur = entry.get("duration") or 0
            dur_str = f"{int(dur)//60}:{int(dur)%60:02d}" if dur else ""
            thumb = entry.get("thumbnail") or (f"https://i.ytimg.com/vi/{entry_id}/hqdefault.jpg" if entry_id else "")
            artist = entry.get("uploader") or entry.get("channel") or "YouTube"

            items.append({
                "index": idx,
                "id": entry_id,
                "title": title,
                "artist": artist,
                "url": entry_url,
                "page_url": entry_url,
                "thumbnail": thumb,
                "duration": dur,
                "duration_str": dur_str,
                "download_subfolder": f"Audiofy/{clean_title}",
            })

        return {
            "success": True,
            "playlist_id": info.get("id") or self.extract_playlist_id(url),
            "playlist_title": playlist_title,
            "clean_title": clean_title,
            "playlist_url": url,
            "total_items": len(items),
            "items": items,
        }

    def download_song(self, url: str, output_dir: str) -> dict:
        """Downloads a single YouTube song in M4A (or highest MP4 fallback) with embedded thumbnail."""
        os.makedirs(output_dir, exist_ok=True)
        ydl_opts = {
            "format": "bestaudio[ext=m4a]/best[ext=mp4]/bestaudio/best",
            "outtmpl": os.path.join(output_dir, "%(title)s.%(ext)s"),
            "noplaylist": True,
            "writethumbnail": True,
            "quiet": True,
            "no_warnings": True,
            "concurrent_fragment_downloads": 4,
            "postprocessors": [
                {"key": "FFmpegMetadata"},
                {"key": "EmbedThumbnail"},
            ],
        }
        self._apply_cookies(ydl_opts)
        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            info = ydl.extract_info(self.normalize_url(url), download=True)
            filename = ydl.prepare_filename(info)
        return {
            "success": True,
            "title": info.get("title"),
            "thumbnail": info.get("thumbnail"),
            "path": filename,
        }

    def download_playlist(
        self,
        url: str,
        output_dir: str,
        limit: Optional[int] = None,
        max_workers: int = 4,
        progress_cb: Optional[Callable[[int, int, str], None]] = None,
    ) -> dict:
        """Concurrently downloads all songs in a YouTube playlist."""
        pl = self.scrape_playlist(url, limit=limit)
        target_dir = os.path.join(output_dir, pl["clean_title"])
        os.makedirs(target_dir, exist_ok=True)
        items = pl["items"]
        results = []

        with ThreadPoolExecutor(max_workers=max_workers) as pool:
            futures = {pool.submit(self.download_song, it["url"], target_dir): it for it in items}
            done = 0
            for fut in as_completed(futures):
                it = futures[fut]
                done += 1
                try:
                    res = fut.result()
                    results.append(res)
                except Exception as e:
                    results.append({"success": False, "title": it["title"], "error": str(e)})
                if progress_cb:
                    progress_cb(done, len(items), it["title"])

        return {
            "success": True,
            "playlist_title": pl["playlist_title"],
            "output_dir": target_dir,
            "total": len(items),
            "results": results,
        }


if __name__ == "__main__":
    import sys
    target = sys.argv[1] if len(sys.argv) > 1 else YouTubeExtractor.sample_url
    ext = YouTubeExtractor()
    if ext.is_catalog_url(target):
        pl = ext.scrape_playlist(target, limit=50)
        print(f"Playlist: {pl['playlist_title']} ({pl['total_items']} songs)")
        for it in pl["items"][:10]:
            print(f"  {it['index']}. [{it['duration_str']}] {it['title']} | thumb={it['thumbnail']}")
    else:
        song = ext.extract_song(target)
        print(f"Song: {song['title']} - {song['artist']} ({song['duration']}s)")
        print(f"Thumbnail: {song['thumbnail']}")
        for fmt in song["formats"]:
            print(f"  - {fmt['resolution']} [{fmt['ext']}]")
