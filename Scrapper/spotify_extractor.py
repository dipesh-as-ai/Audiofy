"""
Spotify Video / Audio Extractor & Downloader Module
Supports individual tracks, albums, and full playlists.
Extracts high-resolution cover art, metadata, and uses yt-dlp + FFmpeg
to extract and tag high-quality MP3 audio files into the target songs directory.
"""

import os
import re
import sys

if sys.stdout and hasattr(sys.stdout, "reconfigure"):
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass
if sys.stderr and hasattr(sys.stderr, "reconfigure"):
    try:
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass

import json
import time
import shutil
import urllib.request
import subprocess
from typing import Optional, Dict, Any, List, Callable
from urllib.parse import urlparse

import requests
import yt_dlp

DEFAULT_USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/124.0.0.0 Safari/537.36"
)

SPOTIFY_URL_PATTERN = re.compile(
    r'(?:https?:\/\/)?(?:open\.)?spotify\.com\/(?:intl-[a-z]+\/)?(?P<type>playlist|track|album|artist)\/(?P<id>[a-zA-Z0-9]+)'
)


def is_spotify_url(url: str) -> bool:
    """Checks if a given string is a valid Spotify URL or URI."""
    if not url:
        return False
    u = url.strip()
    if u.startswith("spotify:"):
        return True
    return bool(SPOTIFY_URL_PATTERN.search(u))


def parse_spotify_url(url: str) -> tuple[Optional[str], Optional[str]]:
    """
    Parses a Spotify URL or URI into (entity_type, entity_id).
    Example: 'https://open.spotify.com/playlist/4HBAjSJ6l7gbrshF2dYUwe' -> ('playlist', '4HBAjSJ6l7gbrshF2dYUwe')
    """
    if not url:
        return None, None
    u = url.strip()
    if u.startswith("spotify:"):
        parts = u.split(":")
        if len(parts) >= 3:
            return parts[1], parts[2]
        return None, None

    m = SPOTIFY_URL_PATTERN.search(u)
    if m:
        return m.group("type"), m.group("id")
    return None, None


def clean_filename(text: str) -> str:
    """Cleans a string to make it safe for Windows / Linux file systems."""
    if not text:
        return "untitled"
    cleaned = re.sub(r'[\\/*?:"<>|]', '', text)
    cleaned = re.sub(r'\s+', ' ', cleaned).strip()
    cleaned = cleaned.rstrip(". ")
    return cleaned[:180] or "untitled"


def format_duration(ms: int) -> str:
    """Converts milliseconds into MM:SS format."""
    try:
        sec = int(ms) // 1000
        m = sec // 60
        s = sec % 60
        return f"{m}:{s:02d}"
    except Exception:
        return ""


def extract_spotify_metadata(url: str) -> Dict[str, Any]:
    """
    Extracts complete metadata for a Spotify track, playlist, or album
    using Spotify's public embed interface (no client credentials required).
    """
    entity_type, entity_id = parse_spotify_url(url)
    if not entity_type or not entity_id:
        raise ValueError(f"Invalid Spotify URL or unsupported entity: '{url}'")

    embed_url = f"https://open.spotify.com/embed/{entity_type}/{entity_id}"
    headers = {"User-Agent": DEFAULT_USER_AGENT}

    resp = requests.get(embed_url, headers=headers, timeout=15)
    if resp.status_code != 200:
        raise RuntimeError(f"Spotify embed returned HTTP {resp.status_code} for '{embed_url}'")

    matches = re.findall(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>', resp.text)
    if not matches:
        raise RuntimeError("Could not find __NEXT_DATA__ script in Spotify embed response")

    data = json.loads(matches[0])
    page_props = data.get("props", {}).get("pageProps", {})
    state_data = page_props.get("state", {}).get("data", {})
    entity = state_data.get("entity", {})

    if not entity:
        raise RuntimeError("No entity structure found in Spotify data payload")

    title = entity.get("name") or entity.get("title") or "Untitled"
    subtitle = entity.get("subtitle") or ""
    
    # Extract best cover art image
    cover_images = []
    cover_art = entity.get("coverArt") or entity.get("visualIdentity", {})
    if isinstance(cover_art, dict):
        if "image" in cover_art and isinstance(cover_art["image"], list):
            cover_images = cover_art["image"]
        elif "sources" in cover_art and isinstance(cover_art["sources"], list):
            cover_images = cover_art["sources"]
    elif isinstance(entity.get("images"), list):
        cover_images = entity.get("images")

    # Pick highest resolution image
    best_cover_url = ""
    if cover_images:
        sorted_covers = sorted(
            cover_images,
            key=lambda x: (x.get("maxWidth") or x.get("width") or x.get("maxHeight") or x.get("height") or 0),
            reverse=True
        )
        best_cover_url = sorted_covers[0].get("url", "")

    # Build tracks list
    tracks = []
    if entity_type in ("playlist", "album"):
        raw_tracks = entity.get("trackList", [])
        for idx, t in enumerate(raw_tracks):
            track_name = t.get("title") or t.get("name") or f"Track {idx+1}"
            track_artist = t.get("subtitle") or subtitle or "Unknown Artist"
            dur_ms = t.get("duration") or t.get("duration_ms") or 0
            
            # Extract true track ID from uri (e.g. 'spotify:track:0M55V4n7l0ULeYP64IcjX7')
            track_uri = t.get("uri", "")
            real_track_id = track_uri.split(":")[-1] if track_uri and ":" in track_uri else (t.get("uid") or t.get("id") or "")
            track_url = f"https://open.spotify.com/track/{real_track_id}" if real_track_id else ""
            
            tracks.append({
                "index": idx + 1,
                "title": track_name,
                "artist": track_artist,
                "duration_ms": dur_ms,
                "duration_str": format_duration(dur_ms),
                "uri": track_uri,
                "uid": real_track_id,
                "track_id": real_track_id,
                "track_url": track_url,
                "preview_url": (t.get("audioPreview") or {}).get("url", ""),
                "cover_url": best_cover_url
            })

        # Concurrently fetch individual album art for each track using Spotify's public oembed endpoint
        from concurrent.futures import ThreadPoolExecutor
        def _fetch_track_cover(trk):
            tid = trk.get("track_id")
            if not tid:
                return trk
            try:
                r = requests.get(
                    f"https://open.spotify.com/oembed?url=https://open.spotify.com/track/{tid}",
                    headers={"User-Agent": DEFAULT_USER_AGENT},
                    timeout=3.5
                )
                if r.status_code == 200:
                    thumb = r.json().get("thumbnail_url")
                    if thumb:
                        trk["cover_url"] = thumb
            except Exception:
                pass
            return trk

        if tracks:
            try:
                with ThreadPoolExecutor(max_workers=min(len(tracks), 8)) as pool:
                    tracks = list(pool.map(_fetch_track_cover, tracks))
            except Exception as e:
                print(f"[!] Warning: Could not fetch track oembed covers: {e}")

    elif entity_type == "track":
        artists_list = entity.get("artists", [])
        if artists_list:
            track_artist = ", ".join(a.get("name") for a in artists_list if a.get("name"))
        else:
            track_artist = subtitle or "Unknown Artist"
        dur_ms = entity.get("duration") or entity.get("duration_ms") or 0
        
        track_uri = entity.get("uri", "")
        real_track_id = track_uri.split(":")[-1] if track_uri and ":" in track_uri else entity_id
        track_url = f"https://open.spotify.com/track/{real_track_id}" if real_track_id else ""
        
        tracks.append({
            "index": 1,
            "title": title,
            "artist": track_artist,
            "duration_ms": dur_ms,
            "duration_str": format_duration(dur_ms),
            "uri": track_uri,
            "uid": real_track_id,
            "track_id": real_track_id,
            "track_url": track_url,
            "preview_url": (entity.get("audioPreview") or {}).get("url", ""),
            "cover_url": best_cover_url
        })

    return {
        "success": True,
        "type": entity_type,
        "id": entity_id,
        "title": title,
        "subtitle": subtitle,
        "cover_url": best_cover_url,
        "total_tracks": len(tracks),
        "tracks": tracks,
        "original_url": url
    }


def download_cover_image(cover_url: str, save_path: str) -> bool:
    """Downloads a cover image file safely."""
    if not cover_url:
        return False
    try:
        req = urllib.request.Request(cover_url, headers={"User-Agent": DEFAULT_USER_AGENT})
        with urllib.request.urlopen(req, timeout=15) as resp:
            data = resp.read()
            os.makedirs(os.path.dirname(os.path.abspath(save_path)), exist_ok=True)
            with open(save_path, "wb") as f:
                f.write(data)
        return True
    except Exception as e:
        print(f"[!] Warning: Could not download cover image from {cover_url}: {e}")
        return False


def embed_id3_metadata(
    mp3_path: str,
    title: str,
    artist: str,
    album: str,
    track_num: Optional[int] = None,
    cover_image_path: Optional[str] = None
) -> bool:
    """
    Uses FFmpeg to embed ID3 tags (Title, Artist, Album, Track number)
    and optional front cover art into an MP3 file.
    """
    if not os.path.exists(mp3_path):
        return False

    temp_output = mp3_path + ".tagged.mp3"
    cmd = ["ffmpeg", "-y", "-i", mp3_path]

    has_cover = cover_image_path and os.path.exists(cover_image_path)
    if has_cover:
        cmd.extend(["-i", cover_image_path, "-map", "0:0", "-map", "1:0", "-c", "copy", "-id3v2_version", "3",
                    "-metadata:s:v", 'title="Album cover"', "-metadata:s:v", 'comment="Cover (front)"'])
    else:
        cmd.extend(["-c", "copy", "-id3v2_version", "3"])

    cmd.extend([
        "-metadata", f"title={title}",
        "-metadata", f"artist={artist}",
        "-metadata", f"album={album}"
    ])
    if track_num:
        cmd.extend(["-metadata", f"track={track_num}"])

    cmd.append(temp_output)

    try:
        subprocess.run(
            cmd,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            check=True,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)
        )
        if os.path.exists(temp_output) and os.path.getsize(temp_output) > 1000:
            os.replace(temp_output, mp3_path)
            return True
        else:
            if os.path.exists(temp_output):
                os.remove(temp_output)
            return False
    except Exception as e:
        if os.path.exists(temp_output):
            os.remove(temp_output)
        print(f"[!] FFmpeg tagging error for {mp3_path}: {e}")
        return False


def download_single_track(
    track_info: Dict[str, Any],
    output_dir: str,
    album_name: str = "Spotify Music",
    cover_path: Optional[str] = None,
    overwrite: bool = False
) -> Dict[str, Any]:
    """
    Downloads a single Spotify track by searching YouTube Music / YouTube,
    extracting high-quality MP3 audio, and embedding metadata + cover art.
    """
    title = track_info.get("title", "Unknown Title")
    artist = track_info.get("artist", "Unknown Artist")
    track_idx = track_info.get("index", 1)

    safe_title = clean_filename(title)
    safe_artist = clean_filename(artist)
    filename = f"{safe_artist} - {safe_title}.mp3"
    target_path = os.path.join(output_dir, filename)

    # Check if file already exists
    if not overwrite and os.path.exists(target_path) and os.path.getsize(target_path) > 100000:
        return {
            "success": True,
            "status": "cached",
            "title": title,
            "artist": artist,
            "path": target_path,
            "filesize": os.path.getsize(target_path)
        }

    os.makedirs(output_dir, exist_ok=True)
    temp_prefix = os.path.join(output_dir, f"_temp_{int(time.time()*1000)}_{safe_title}")

    # Search queries: first attempt YouTube Music/Audio, fallback to broad query
    search_queries = [
        f"{artist} - {title} audio",
        f"{artist} - {title}",
        f"{title} {artist}"
    ]

    downloaded = False
    downloaded_file = ""

    ydl_opts = {
        'format': 'bestaudio/best',
        'outtmpl': temp_prefix + '.%(ext)s',
        'postprocessors': [{
            'key': 'FFmpegExtractAudio',
            'preferredcodec': 'mp3',
            'preferredquality': '192',
        }],
        'quiet': True,
        'no_warnings': True,
        'user_agent': DEFAULT_USER_AGENT
    }

    for q in search_queries:
        try:
            with yt_dlp.YoutubeDL(ydl_opts) as ydl:
                ydl.download([f"ytsearch1:{q}"])

            expected_mp3 = temp_prefix + ".mp3"
            if os.path.exists(expected_mp3) and os.path.getsize(expected_mp3) > 50000:
                downloaded_file = expected_mp3
                downloaded = True
                break
        except Exception as e:
            continue

    if not downloaded or not os.path.exists(downloaded_file):
        # Clean up any leftover temporary files
        for f in os.listdir(output_dir):
            if f.startswith(os.path.basename(temp_prefix)):
                try:
                    os.remove(os.path.join(output_dir, f))
                except Exception:
                    pass
        return {
            "success": False,
            "status": "failed",
            "title": title,
            "artist": artist,
            "error": "No matching audio stream found on YouTube"
        }

    # Tag audio with ID3 metadata and album/playlist cover art
    temp_cover_file = None
    active_cover_path = cover_path
    if (not active_cover_path or not os.path.exists(active_cover_path)) and track_info.get("cover_url"):
        temp_cover_file = os.path.join(output_dir, f"_cov_{int(time.time()*1000)}_{safe_title}.jpg")
        if download_cover_image(track_info["cover_url"], temp_cover_file):
            active_cover_path = temp_cover_file

    embed_id3_metadata(
        mp3_path=downloaded_file,
        title=title,
        artist=artist,
        album=album_name,
        track_num=track_idx,
        cover_image_path=active_cover_path
    )

    if temp_cover_file and os.path.exists(temp_cover_file):
        try:
            os.remove(temp_cover_file)
        except Exception:
            pass

    # Rename temp MP3 to final target destination
    try:
        if os.path.exists(target_path):
            os.remove(target_path)
        os.replace(downloaded_file, target_path)
    except Exception as e:
        target_path = downloaded_file

    return {
        "success": True,
        "status": "downloaded",
        "title": title,
        "artist": artist,
        "path": target_path,
        "filesize": os.path.getsize(target_path) if os.path.exists(target_path) else 0
    }


def download_spotify_playlist(
    playlist_url: str,
    output_dir: str,
    progress_callback: Optional[Callable[[Dict[str, Any]], None]] = None,
    max_workers: int = 3
) -> Dict[str, Any]:
    """
    Downloads an entire Spotify playlist or album with its cover image,
    saving all MP3 tracks with ID3 tags into output_dir concurrently.
    """
    import threading
    from concurrent.futures import ThreadPoolExecutor, as_completed

    print(f"[*] Extracting Spotify playlist metadata: {playlist_url}")
    meta = extract_spotify_metadata(playlist_url)

    playlist_name = meta.get("title", "Spotify Playlist")
    clean_pl_name = clean_filename(playlist_name).rstrip(". ")
    cover_url = meta.get("cover_url", "")
    tracks = meta.get("tracks", [])
    total_tracks = len(tracks)

    # Ensure a dedicated subfolder for the playlist
    norm_out = os.path.normpath(output_dir)
    if os.path.basename(norm_out).lower() != clean_pl_name.lower():
        target_dir = os.path.join(norm_out, clean_pl_name)
    else:
        target_dir = norm_out

    os.makedirs(target_dir, exist_ok=True)

    # Download playlist cover image
    cover_path = os.path.join(target_dir, "cover.jpg")
    playlist_cover_path = os.path.join(target_dir, "playlist_cover.jpg")
    has_cover = False
    if cover_url:
        print(f"[*] Downloading playlist cover image...")
        if download_cover_image(cover_url, cover_path):
            has_cover = True
            try:
                shutil.copyfile(cover_path, playlist_cover_path)
            except Exception:
                pass
            print(f"[+] Playlist cover saved to: {cover_path}")

    print(f"[*] Starting concurrent download of {total_tracks} tracks (workers={max_workers}) into '{target_dir}'...")

    results = [None] * total_tracks
    lock = threading.Lock()
    processed_count = 0
    completed_count = 0
    cached_count = 0
    failed_count = 0

    def _worker(idx_and_track):
        idx, trk = idx_and_track
        tr_res = download_single_track(
            track_info=trk,
            output_dir=target_dir,
            album_name=playlist_name,
            cover_path=cover_path if has_cover else None,
            overwrite=False
        )
        return idx, tr_res

    with ThreadPoolExecutor(max_workers=max_workers) as executor:
        futures = {executor.submit(_worker, (i, t)): i for i, t in enumerate(tracks)}
        for future in as_completed(futures):
            idx, res = future.result()
            results[idx] = res

            with lock:
                processed_count += 1
                status = res.get("status")
                if status == "cached":
                    cached_count += 1
                    status_badge = "[Cached]"
                elif res.get("success"):
                    completed_count += 1
                    sz = round(res.get("filesize", 0) / (1024 * 1024), 2)
                    status_badge = f"[Done {sz}MB]"
                else:
                    failed_count += 1
                    status_badge = "[Failed]"

                fname = os.path.basename(res.get("path", res.get("title", "track")))
                print(f"[{processed_count}/{total_tracks}] {status_badge} {fname}")

                if progress_callback:
                    progress_callback({
                        "current": processed_count,
                        "total": total_tracks,
                        "completed": completed_count + cached_count,
                        "failed": failed_count,
                        "current_track": fname,
                        "percent": round((processed_count / total_tracks) * 100, 1)
                    })

    # Filter any None
    valid_results = [r for r in results if r]
    total_size_bytes = sum(r.get("filesize", 0) for r in valid_results if r.get("filesize"))
    total_size_mb = round(total_size_bytes / (1024 * 1024), 2)

    summary_data = {
        "success": True,
        "playlist_name": playlist_name,
        "cover_path": cover_path if has_cover else None,
        "total_tracks": total_tracks,
        "downloaded": completed_count,
        "cached": cached_count,
        "failed": failed_count,
        "total_size_mb": total_size_mb,
        "output_dir": target_dir,
        "tracks": valid_results
    }

    try:
        summary_file = os.path.join(target_dir, "scraping_summary.json")
        with open(summary_file, "w", encoding="utf-8") as f:
            json.dump(summary_data, f, indent=2, ensure_ascii=False)
    except Exception:
        pass

    return summary_data


if __name__ == "__main__":
    test_url = "https://open.spotify.com/playlist/4HBAjSJ6l7gbrshF2dYUwe"
    songs_dir = os.path.abspath(os.path.join(os.path.dirname(__file__), "songs"))
    print(f"Running Spotify Downloader test on: {test_url}")
    print(f"Target Songs Directory: {songs_dir}")
    summary = download_spotify_playlist(test_url, songs_dir)
    print("\n" + "=" * 50)
    print("SPOTIFY DOWNLOAD SUMMARY")
    print(f"Playlist: {summary['playlist_name']}")
    print(f"Total Tracks: {summary['total_tracks']}")
    print(f"Newly Downloaded: {summary['downloaded']}")
    print(f"Already Cached: {summary['cached']}")
    print(f"Failed: {summary['failed']}")
    print(f"Total Size: {summary['total_size_mb']} MB")
    print("=" * 50)
