"""
Instagram reel / post extractor for Audiofy.

Works logged-out. The primary route is the public embed page, which carries the reel's
`video_url`, its music credit (`clips_music_attribution_info`) and the caption, but only
when the request looks like a browser navigation (the `Sec-Fetch-Mode: navigate` header).
yt-dlp is used only as a fallback when the embed page has no video.

Self-test:  python instagram.py https://www.instagram.com/reel/<code>/
"""
import html
import json
import os
import re
import sys
import urllib.parse
from typing import Any, Dict, Optional

try:
    import yt_dlp
except ImportError:  # optional: only needed for the fallback route
    yt_dlp = None

try:
    from curl_cffi import requests as _http

    def _get(url, headers=None, timeout=20, stream=False, allow_redirects=True):
        return _http.get(url, impersonate="chrome124", headers=headers, timeout=timeout,
                         stream=stream, allow_redirects=allow_redirects)
except ImportError:
    import requests as _http

    def _get(url, headers=None, timeout=20, stream=False, allow_redirects=True):
        return _http.get(url, headers=headers, timeout=timeout, stream=stream,
                         allow_redirects=allow_redirects)

try:
    from bs4 import BeautifulSoup
except ImportError:  # optional: only needed for image posts
    BeautifulSoup = None

USER_AGENT = (
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
)


def _fallback_clean_filename(text: str) -> str:
    if not text:
        return "untitled"
    cleaned = re.sub(r'[\\/*?:"<>|]', "", text)
    cleaned = re.sub(r"\s+", " ", cleaned).strip().rstrip(". ")
    return cleaned[:180] or "untitled"


# `base` is part of the larger downloader project; this file must also run on its own.
try:
    from .base import BaseExtractor, clean_filename  # noqa: F401
except ImportError:
    try:
        from base import BaseExtractor, clean_filename  # noqa: F401
    except ImportError:
        class BaseExtractor:  # minimal stand-in
            pass

        clean_filename = _fallback_clean_filename

# Headers that make Instagram serve the full embed page (video_url + music + caption).
# Without Sec-Fetch-Mode: navigate it returns a stripped page with no video data.
EMBED_HEADERS = {
    "User-Agent": USER_AGENT,
    "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
    "Accept-Language": "en-US,en;q=0.9",
    "Sec-Fetch-Dest": "iframe",
    "Sec-Fetch-Mode": "navigate",
    "Sec-Fetch-Site": "cross-site",
    "Upgrade-Insecure-Requests": "1",
}

MAX_VIDEO_BYTES = 25 * 1024 * 1024
# The optional segment is a username; "share/" app links carry a share token, not the shortcode.
_SHORTCODE_RE = re.compile(r"instagr(?:am\.com|\.am)/(?:(?!share/)[A-Za-z0-9_.]+/)?(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)")
_ORIGINAL_AUDIO_RE = re.compile(r"^\s*original (audio|sound)\b", re.I)


def deep_unescape(s: str, passes: int = 5) -> str:
    """Peel nested JSON-string escaping (the embed page escapes URLs 2-3 levels deep)."""
    for _ in range(passes):
        if "\\" not in s:
            break
        try:
            s = json.loads('"' + s.replace('"', '\\"') + '"')
        except ValueError:
            s = s.replace("\\/", "/").replace('\\"', '"')
    return s


def _load_escaped_json(raw: str) -> Dict[str, Any]:
    """Peel one escaping level at a time and stop as soon as the object parses.

    Unescaping past that point would turn an escaped quote inside a value into a bare one."""
    s = raw
    for _ in range(6):
        try:
            data = json.loads(s)
            return data if isinstance(data, dict) else {}
        except ValueError:
            pass
        if "\\" not in s:
            break
        try:
            # An escaped object is valid JSON-string content as-is (its quotes are already escaped)
            s = json.loads('"' + s + '"')
        except ValueError:
            break
    return {}


def parse_embed(page: str) -> Dict[str, Any]:
    """Pulls video_url, the music credit and the caption out of an embed page."""
    video = None
    m = re.search(r'video_url[\\"]*:[\\"]*(https[^"]*?)[\\]*"', page)
    if m:
        video = deep_unescape(m.group(1))
        if not video.startswith("http"):
            video = None

    music = None
    m = re.search(r'clips_music_attribution_info[\\"]*:(\{.*?\})', page)
    if m:
        data = _load_escaped_json(m.group(1))
        song = (data.get("song_name") or "").strip()
        artist = (data.get("artist_name") or "").strip()
        original = bool(data.get("uses_original_audio")) or bool(_ORIGINAL_AUDIO_RE.match(song))
        if song or artist:
            music = {"song": song, "artist": artist, "original_audio": original}

    caption = ""
    m = re.search(r'<div class="Caption"[^>]*>(.*?)<div class="CaptionComments"', page, re.S) \
        or re.search(r'<div class="Caption"[^>]*>(.*?)</div>', page, re.S)
    if m:
        inner = re.sub(r'<a class="CaptionUsername"[^>]*>.*?</a>', " ", m.group(1), flags=re.S)
        inner = re.sub(r"<br\s*/?>", "\n", inner)
        caption = html.unescape(re.sub(r"<[^>]+>", " ", inner))
        caption = re.sub(r"[ \t]+", " ", caption).strip()

    author = ""
    m = re.search(r'<a class="CaptionUsername"[^>]*>(.*?)</a>', page, re.S)
    if m:
        author = html.unescape(re.sub(r"<[^>]+>", "", m.group(1))).strip()

    return {"video_url": video, "music": music, "caption": caption, "author": author}


class InstagramExtractor(BaseExtractor):
    """
    Instagram reel / video / image-post extractor.
    - Reels: video URL, music credit and caption from the public embed page (no login).
    - Image posts and carousels: highest-resolution images from the embed page.
    - Normalises share links (tracking params, /<user>/reel/<code>, /share/ redirects).
    """

    portal_id = "instagram"
    portal_name = "Instagram"
    badge_color = "#e1306c"
    sample_url = "https://www.instagram.com/reel/Ddpy-zgM7Ta/"
    categories = [
        {"name": "Reels", "url": "https://www.instagram.com/reels/"},
        {"name": "Explore", "url": "https://www.instagram.com/explore/"},
    ]

    # ---------- URL handling ----------
    def is_platform_url(self, url: str) -> bool:
        try:
            host = (urllib.parse.urlparse(url or "").hostname or "").lower().rstrip(".")
        except Exception:
            return False
        return host in {
            "instagram.com", "www.instagram.com", "m.instagram.com",
            "instagr.am", "www.instagr.am",
        } or host.endswith(".instagram.com") or host.endswith(".cdninstagram.com")

    def is_catalog_url(self, url: str) -> bool:
        u = (url or "").lower().strip()
        if not self.is_platform_url(u):
            return False
        if "/p/" in u or "/reel/" in u or "/reels/" in u or "/tv/" in u:
            return False
        return any(k in u for k in ["/explore", "/stories/", "/tags/"])

    def shortcode(self, url: str) -> Optional[str]:
        """Shortcode from any reel/post link; follows /share/ short links to the real URL."""
        u = (url or "").strip()
        m = _SHORTCODE_RE.search(u)
        if m:
            return m.group(1)
        if "/share/" in u and self.is_platform_url(u):
            try:
                r = _get(u, headers=EMBED_HEADERS, timeout=15)
                m = _SHORTCODE_RE.search(str(r.url)) or _SHORTCODE_RE.search(r.text[:200000])
                if m:
                    return m.group(1)
            except Exception:
                return None
        return None

    def normalize_url(self, url: str) -> str:
        """Canonical https://www.instagram.com/<kind>/<code>/ without tracking params."""
        u = (url or "").strip()
        code = self.shortcode(u)
        if not code:
            return u.split("?")[0]
        kind = "p" if "/p/" in u else ("tv" if "/tv/" in u else "reel")
        return f"https://www.instagram.com/{kind}/{code}/"

    # ---------- embed page ----------
    def _fetch_embed(self, code: str) -> Optional[Dict[str, Any]]:
        last = None
        for kind in ("reel", "p"):
            try:
                r = _get(f"https://www.instagram.com/{kind}/{code}/embed/captioned/",
                         headers=EMBED_HEADERS, timeout=20)
            except Exception as e:  # network error: try the next form
                last = e
                continue
            if r.status_code != 200:
                continue
            data = parse_embed(r.text)
            data["page"] = r.text
            if data["video_url"] or data["music"] or data["caption"]:
                return data
        if last:
            print(f"[-] Embed fetch failed: {last}")
        return None

    # ---------- public API ----------
    def extract_video(self, url: str) -> dict:
        # Resolve once: for /share/ links this is a network round trip.
        code = self.shortcode(url)
        if not code:
            raise ValueError("Couldn't read this Instagram link. Open the post in Instagram and copy its link again.")
        kind = "p" if "/p/" in url else ("tv" if "/tv/" in url else "reel")
        clean_url = f"https://www.instagram.com/{kind}/{code}/"
        print(f"[*] [Instagram Extractor] Analyzing: {clean_url}")

        embed = self._fetch_embed(code) if code else None
        if embed and embed.get("video_url"):
            return self._adapt_embed_video(embed, code, url)

        if yt_dlp is not None:
            try:
                with yt_dlp.YoutubeDL({"quiet": True, "no_warnings": True, "skip_download": True}) as ydl:
                    info = ydl.extract_info(clean_url, download=False)
                if info.get("formats") and any(f.get("vcodec") not in (None, "none") for f in info["formats"]):
                    result = self._adapt_ytdlp_video(info, clean_url, url)
                    if embed:
                        result["music"] = embed.get("music")
                        result["caption"] = embed.get("caption", "")
                    return result
            except Exception as e:
                print(f"[-] yt-dlp could not read it: {str(e).splitlines()[0][:160]}")

        # No video anywhere: treat it as an image post / carousel.
        return self._extract_post_images(clean_url, embed, code)

    def download_video(self, video_url: str, path: str, max_bytes: int = MAX_VIDEO_BYTES) -> int:
        """Downloads the reel video to `path` (capped at max_bytes). Returns the byte count."""
        r = _get(video_url, headers={"User-Agent": USER_AGENT, "Referer": "https://www.instagram.com/"},
                 timeout=30, stream=True)
        if r.status_code != 200:
            raise RuntimeError(f"Instagram video download failed (HTTP {r.status_code})")
        total = 0
        try:
            with open(path, "wb") as out:
                for chunk in r.iter_content(64 * 1024):
                    if not chunk:
                        continue
                    total += len(chunk)
                    if total > max_bytes:
                        raise RuntimeError("Video is too large to download")
                    out.write(chunk)
        except Exception:
            if os.path.exists(path):
                os.remove(path)
            raise
        return total

    # ---------- adapters ----------
    def _adapt_embed_video(self, embed: dict, code: str, original_url: str) -> dict:
        author = embed.get("author") or ""
        caption = embed.get("caption") or ""
        first_line = caption.splitlines()[0][:60] if caption else ""
        raw_title = " - ".join(x for x in (author, first_line) if x) or f"Instagram Reel {code}"
        thumb = ""
        m = re.search(r'<img class="EmbeddedMediaImage"[^>]*src="([^"]+)"', embed.get("page", ""))
        if m:
            thumb = html.unescape(m.group(1))
        return {
            "title": clean_filename(raw_title),
            "thumbnail": thumb,
            "duration": 0,
            "stream_url": embed["video_url"],
            "original_url": original_url,
            "http_headers": {"User-Agent": USER_AGENT, "Referer": "https://www.instagram.com/"},
            "formats": [{
                "format_id": "best",
                "resolution": "Original Quality (MP4)",
                "filesize_approx": "Original",
                "stream_url": embed["video_url"],
                "url": embed["video_url"],
            }],
            "source": "Instagram (Reel / Video)",
            "download_subfolder": "Instagram",
            "is_gallery": False,
            "shortcode": code,
            "music": embed.get("music"),
            "caption": caption,
        }

    def _extract_post_images(self, url: str, embed: Optional[dict] = None,
                             shortcode: Optional[str] = None) -> Dict[str, Any]:
        """Extracts high-resolution images from an Instagram post or carousel."""
        shortcode = shortcode or self.shortcode(url)
        if not shortcode:
            raise ValueError("Couldn't read this Instagram link.")
        page = (embed or {}).get("page")
        if page is None:
            resp = _get(f"https://www.instagram.com/p/{shortcode}/embed/captioned/", headers=EMBED_HEADERS, timeout=20)
            if resp.status_code != 200:
                raise RuntimeError(f"Instagram post could not be loaded (HTTP {resp.status_code})")
            page = resp.text
        parsed = parse_embed(page)
        caption, author = parsed["caption"], parsed["author"]

        images = []
        if BeautifulSoup is not None:
            soup = BeautifulSoup(page, "html.parser")
            for img in soup.find_all("img"):
                src = img.get("src", "")
                srcset = img.get("srcset", "")
                classes = img.get("class") or []
                if "s100x100" in src or "Avatar" in classes:
                    continue
                best = src
                if srcset:
                    cands = []
                    for part in srcset.split(","):
                        pieces = part.strip().split(" ")
                        w_str = re.sub(r"\D", "", pieces[-1]) if len(pieces) > 1 else "0"
                        cands.append((int(w_str) if w_str else 0, pieces[0]))
                    if cands:
                        best = max(cands, key=lambda x: x[0])[1]
                if best and ("fbcdn.net" in best or "cdninstagram.com" in best) and best not in images:
                    images.append(best)

        clean_caption = re.sub(r"[\r\n\t]+", " ", caption).strip()
        if author and clean_caption:
            raw_title = f"{author} - {clean_caption[:60]}"
        elif clean_caption:
            raw_title = clean_caption[:60]
        elif author:
            raw_title = f"{author} - Instagram Post {shortcode}"
        else:
            raw_title = f"Instagram Post {shortcode}"
        title = clean_filename(raw_title)

        formats = [{"format_id": f"img_{i}", "resolution": f"Photo {i} (HD Image)", "filesize_approx": "High Quality Photo"}
                   for i, _ in enumerate(images, 1)]
        first_img = images[0] if images else url
        return {
            "title": title,
            "thumbnail": first_img,
            "duration": len(images),
            "stream_url": first_img,
            "original_url": url,
            "http_headers": {"User-Agent": USER_AGENT, "Referer": "https://www.instagram.com/"},
            "formats": formats or [{"format_id": "best", "resolution": f"{len(images)} Images HD", "filesize_approx": "Carousel"}],
            "source": "Instagram (Image Post)",
            "download_subfolder": "Instagram",
            "is_gallery": True,
            "is_instagram_post": True,
            "music": parsed["music"],
            "caption": caption,
            "gallery_data": {
                "shortcode": shortcode,
                "author": author,
                "caption": caption,
                "title": title,
                "images": images,
                "total_images": len(images),
            },
        }

    def _adapt_ytdlp_video(self, info: dict, clean_url: str, original_url: str) -> dict:
        title = clean_filename(info.get("title") or "Instagram Video")
        best_direct_url = info.get("url") or ""
        formats, seen_res = [], set()
        raw_formats = sorted(
            info.get("formats", []),
            key=lambda x: (x.get("height") or 0, x.get("tbr") or 0, x.get("filesize") or 0),
            reverse=True,
        )
        for f in raw_formats:
            h = f.get("height") or 0
            f_url = f.get("url")
            if not f_url or f.get("vcodec") == "none":
                continue
            if not best_direct_url:
                best_direct_url = f_url
            if h and h in seen_res:
                continue
            if h:
                seen_res.add(h)
            approx_bytes = f.get("filesize") or f.get("filesize_approx")
            size_str = f"~{round(approx_bytes / (1024 * 1024))} MB" if approx_bytes else (f"{h}p" if h else "Original")
            if h >= 1440:
                badge = f"{h}p 2K QHD (Original)"
            elif h >= 1080:
                badge = f"{h}p Full HD (Original)"
            elif h >= 720:
                badge = f"{h}p HD"
            elif h:
                badge = f"{h}p"
            else:
                badge = "Original Quality"
            formats.append({"format_id": str(h) if h else "best", "resolution": badge,
                            "filesize_approx": size_str, "stream_url": f_url, "url": f_url})

        if not formats and best_direct_url:
            formats = [{"format_id": "best", "resolution": "Original Quality (HD MP4)", "filesize_approx": "Original",
                        "stream_url": best_direct_url, "url": best_direct_url}]
        return {
            "title": title,
            "thumbnail": info.get("thumbnail") or "",
            "duration": info.get("duration") or 0,
            "stream_url": best_direct_url or clean_url,
            "original_url": original_url,
            "http_headers": {"User-Agent": USER_AGENT, "Referer": "https://www.instagram.com/"},
            "formats": formats,
            "source": "Instagram (Reel / Video)",
            "download_subfolder": "Instagram",
            "is_gallery": False,
            "music": None,
            "caption": info.get("description") or "",
        }

    def crawl_catalog(self, url: str, max_pages: int = 1) -> dict:
        return {"catalog_title": "Instagram Explore", "catalog_url": url, "total_items": 0, "items": []}


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print("usage: python instagram.py <instagram reel/post link> [output.mp4]")
        sys.exit(2)
    ex = InstagramExtractor()
    link = sys.argv[1]
    info = ex.extract_video(link)
    print("shortcode :", ex.shortcode(link))
    print("title     :", info["title"])
    print("music     :", info.get("music"))
    print("caption   :", (info.get("caption") or "")[:120].replace("\n", " "))
    if not info.get("is_gallery"):
        out = sys.argv[2] if len(sys.argv) > 2 else os.path.join(os.getcwd(), f"reel_{ex.shortcode(link)}.mp4")
        size = ex.download_video(info["stream_url"], out)
        print(f"video     : {size} bytes -> {out}")
    else:
        print("images    :", info["gallery_data"]["total_images"])
