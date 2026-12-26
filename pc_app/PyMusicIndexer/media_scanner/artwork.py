"""
Album Art Manager & Online Fetcher Module
=========================================
Locates local album art from audio directories, extracts from VLC cache,
fetches high-resolution cover artwork from free online public APIs
(iTunes Search, Deezer), and caches images locally for embedding into tags.
"""

from __future__ import annotations

import os
import re
import json
import urllib.request
import urllib.parse
from typing import Optional, List, Dict, Any, Tuple

from .metadata import AudioMetadata, COVER_FILENAMES

ARTWORK_CACHE_DIR = "album_art_cache"


GENERIC_SHARED_FOLDER_NAMES = {
    "music", "my music", "downloads", "download", "audio", "songs",
    "media", "mp3", "flac", "wav", "local", "desktop", "documents",
    "public music", "shared music", "onedrive", "tracks", "library",
}


def sanitize_filename(name: str) -> str:
    """Sanitize string for safe filenames on Windows."""
    clean = re.sub(r'[\\/*?:"<>|]', "", name or "").strip()
    return clean[:60] if clean else "unknown"


def is_unknown_value(val: Optional[str]) -> bool:
    s = (val or "").strip().lower()
    return (not s) or s in (
        "unknown", "unknown artist", "unknown album", "untitled",
        "various", "various artists", "none", "null", "n/a",
    )


def is_polluted_art_path(art_path: Optional[str]) -> bool:
    """Detect bogus shared/unknown cache paths that previously caused 1 image to appear on unrelated songs."""
    if not art_path:
        return True
    p = str(art_path).strip()
    if p.startswith("attachment://"):
        return True
    if p.startswith("file:///"):
        p = urllib.parse.unquote(p[8:]).replace("/", os.sep)
    p_low = p.lower().replace("/", "\\")
    base = os.path.basename(p_low)
    if base in ("albumartsmall.jpg", "thumbs.db", "desktop.ini") or base.startswith("albumart_"):
        return True
    if "\\unknown artist\\" in p_low or "\\unknown album\\" in p_low:
        return True
    if base.endswith("_unknown album.jpg") or base.endswith("_unknown.jpg") or base.startswith("unknown_"):
        return True
    if not os.path.isfile(p):
        return True
    try:
        if os.path.getsize(p) < 16:
            return True
    except OSError:
        return True
    return False


class AlbumArtManager:
    """Discovers, fetches, and caches album artwork without cross-song collisions."""

    _cache_dir: str = ARTWORK_CACHE_DIR

    @classmethod
    def set_cache_directory(cls, dir_path: str):
        cls._cache_dir = os.path.abspath(dir_path)
        os.makedirs(cls._cache_dir, exist_ok=True)

    @classmethod
    def get_cache_directory(cls) -> str:
        os.makedirs(cls._cache_dir, exist_ok=True)
        return cls._cache_dir

    @classmethod
    def _is_dedicated_album_folder(cls, folder: str, album: str = "") -> bool:
        """Return True only when `folder` looks like a single-album directory rather than a generic dump folder."""
        try:
            folder_name = os.path.basename(os.path.normpath(folder)).strip().lower()
            if not folder_name or folder_name in GENERIC_SHARED_FOLDER_NAMES:
                return False
            if not is_unknown_value(album):
                alb_clean = sanitize_filename(album).lower()
                if alb_clean and (alb_clean in folder_name or folder_name in alb_clean):
                    return True
            # Count audio files in folder: if only 1 audio file lives in its own folder, cover.jpg belongs to it
            audio_count = 0
            for entry in os.listdir(folder):
                _, ext = os.path.splitext(entry)
                if ext.lower() in (".mp3", ".flac", ".wav", ".m4a", ".aac", ".ogg", ".opus", ".wma", ".aiff"):
                    audio_count += 1
                    if audio_count > 1:
                        break
            if audio_count <= 1:
                return True
            # Multi-track subfolder that isn't a generic root name is acceptable only if the song has a real album
            return not is_unknown_value(album)
        except Exception:
            return False

    @classmethod
    def find_local_artwork(cls, file_path: str, album: str = "") -> Optional[str]:
        """
        Searches the file's parent directory for artwork belonging specifically to this track or its dedicated album folder.
        Never grabs a random unrelated .jpg from a shared folder.
        """
        if not file_path:
            return None
        try:
            abs_fp = os.path.abspath(file_path)
            folder = os.path.dirname(abs_fp)
            if not os.path.isdir(folder):
                return None

            song_stem = os.path.splitext(os.path.basename(abs_fp))[0].strip().lower()
            alb_stem = "" if is_unknown_value(album) else sanitize_filename(album).strip().lower()
            entries = os.listdir(folder)

            # 1. Exact per-song image match (<song_filename>.jpg/.png)
            for entry in entries:
                stem, ext = os.path.splitext(entry)
                if ext.lower() in (".jpg", ".jpeg", ".png") and stem.strip().lower() == song_stem:
                    full_p = os.path.join(folder, entry)
                    if not is_polluted_art_path(full_p):
                        return full_p

            # 2. Exact album-named image match (<album_name>.jpg/.png)
            if alb_stem:
                for entry in entries:
                    stem, ext = os.path.splitext(entry)
                    if ext.lower() in (".jpg", ".jpeg", ".png") and stem.strip().lower() == alb_stem:
                        full_p = os.path.join(folder, entry)
                        if not is_polluted_art_path(full_p):
                            return full_p

            # 3. Standard album cover filenames (cover.jpg, folder.jpg, front.jpg) ONLY in a dedicated album folder
            if cls._is_dedicated_album_folder(folder, album=album):
                for entry in entries:
                    if entry.lower() in COVER_FILENAMES:
                        full_p = os.path.join(folder, entry)
                        if not is_polluted_art_path(full_p):
                            return full_p
        except Exception:
            pass

        return None

    @classmethod
    def find_vlc_cached_art(cls, artist: str, album: str) -> Optional[str]:
        """Checks if VLC has previously cached artwork for a specific known artist & known album."""
        if is_unknown_value(artist) or is_unknown_value(album):
            return None
        appdata = os.environ.get("APPDATA")
        if not appdata:
            return None

        vlc_art_dir = os.path.join(appdata, "vlc", "art", "artistalbum", sanitize_filename(artist), sanitize_filename(album))
        if os.path.isdir(vlc_art_dir):
            for f in ("art.jpg", "art.png", "art.jpeg"):
                cand = os.path.join(vlc_art_dir, f)
                if not is_polluted_art_path(cand):
                    return cand
        return None

    _url_cache_file: str = "album_art_urls.json"
    _url_cache: Dict[str, str] = {}
    _cache_loaded: bool = False

    @classmethod
    def _build_cache_identity(cls, artist: str, album: str, title: Optional[str] = None) -> Tuple[Optional[str], Optional[str]]:
        """Return (url_cache_key, local_filename) without ever colliding distinct songs under Unknown Album."""
        art_clean = "" if is_unknown_value(artist) else artist.strip()
        alb_clean = "" if is_unknown_value(album) else album.strip()
        ttl_clean = "" if is_unknown_value(title) else (title or "").strip()

        if alb_clean and art_clean:
            key = f"alb__{art_clean.lower()}__{alb_clean.lower()}"
            fname = f"alb_{sanitize_filename(art_clean)}_{sanitize_filename(alb_clean)}.jpg"
            return key, fname
        if ttl_clean and art_clean:
            key = f"trk__{art_clean.lower()}__{ttl_clean.lower()}"
            fname = f"trk_{sanitize_filename(art_clean)}_{sanitize_filename(ttl_clean)}.jpg"
            return key, fname
        if ttl_clean and not art_clean and alb_clean:
            key = f"alb_various__{alb_clean.lower()}"
            fname = f"alb_various_{sanitize_filename(alb_clean)}.jpg"
            return key, fname
        return None, None

    @classmethod
    def _load_url_cache(cls):
        if cls._cache_loaded:
            return
        cls._cache_loaded = True
        cache_path = os.path.join(cls.get_cache_directory(), cls._url_cache_file)
        if os.path.isfile(cache_path):
            try:
                with open(cache_path, "r", encoding="utf-8") as f:
                    raw = json.load(f)
                # Drop old polluted keys ending in `__` or `__unknown album`
                cls._url_cache = {
                    k: v for k, v in (raw.items() if isinstance(raw, dict) else [])
                    if isinstance(k, str)
                    and isinstance(v, str)
                    and not k.endswith("__")
                    and not k.endswith("__unknown album")
                    and not k.startswith("unknown artist__")
                }
            except Exception:
                cls._url_cache = {}

    @classmethod
    def _save_url_cache(cls):
        cache_path = os.path.join(cls.get_cache_directory(), cls._url_cache_file)
        try:
            with open(cache_path, "w", encoding="utf-8") as f:
                json.dump(cls._url_cache, f, indent=2)
        except Exception:
            pass

    @classmethod
    def get_cached_image_url(cls, artist: str, album: str, title: Optional[str] = None) -> Optional[str]:
        """Check if a direct image link has been previously discovered and cached for this exact album or track."""
        cls._load_url_cache()
        key, _ = cls._build_cache_identity(artist, album, title)
        if not key:
            return None
        if key in cls._url_cache:
            return cls._url_cache[key]
        # Backwards-compat lookup only when BOTH artist and album are genuinely known
        if not is_unknown_value(artist) and not is_unknown_value(album):
            legacy_key = f"{artist.lower().strip()}__{album.lower().strip()}"
            return cls._url_cache.get(legacy_key)
        return None

    @classmethod
    def get_online_image_url(cls, artist: str, album: str, title: Optional[str] = None) -> Optional[str]:
        """
        Queries Apple iTunes CDN, Deezer CDN, and MusicBrainz Cover Art Archive
        for verified high-resolution cover image file links (.jpg / .png).
        """
        key, _ = cls._build_cache_identity(artist, album, title)
        if not key:
            return None

        cached = cls.get_cached_image_url(artist, album, title)
        if cached:
            return cached

        art_clean = "" if is_unknown_value(artist) else artist.strip()
        alb_clean = "" if is_unknown_value(album) else album.strip()
        ttl_clean = "" if is_unknown_value(title) else (title or "").strip()

        def _artist_matches(candidate_artist: str) -> bool:
            if not art_clean:
                return True
            ca = (candidate_artist or "").strip().lower()
            if not ca:
                return False
            a_low = art_clean.lower()
            primary = re.split(r"[,;&/]|feat\.?|ft\.?", a_low)[0].strip()
            return (a_low in ca) or (ca in a_low) or (bool(primary) and primary in ca)

        img_url = None
        import ssl
        ctx = ssl.create_default_context()
        ctx.check_hostname = False
        ctx.verify_mode = ssl.CERT_NONE

        # 1. Try iTunes Search API - album entity when real album is known
        if alb_clean:
            try:
                q_str = f"{art_clean} {alb_clean}".strip()
                itunes_url = f"https://itunes.apple.com/search?term={urllib.parse.quote(q_str)}&entity=album&limit=5"
                req = urllib.request.Request(itunes_url, headers={"User-Agent": "AntigravityMusicPlayer/1.3"})
                with urllib.request.urlopen(req, timeout=5, context=ctx) as response:
                    payload = json.loads(response.read().decode("utf-8"))
                    for r in payload.get("results", []):
                        if _artist_matches(r.get("artistName", "")) and r.get("artworkUrl100"):
                            img_url = r["artworkUrl100"].replace("100x100bb", "600x600bb")
                            break
            except Exception:
                pass

        # 2. Try iTunes Search API - song entity (for singles or tracks without album)
        if not img_url and ttl_clean:
            try:
                q_str = f"{art_clean} {ttl_clean}".strip()
                itunes_url = f"https://itunes.apple.com/search?term={urllib.parse.quote(q_str)}&entity=song&limit=5"
                req = urllib.request.Request(itunes_url, headers={"User-Agent": "AntigravityMusicPlayer/1.3"})
                with urllib.request.urlopen(req, timeout=5, context=ctx) as response:
                    payload = json.loads(response.read().decode("utf-8"))
                    for r in payload.get("results", []):
                        if _artist_matches(r.get("artistName", "")) and r.get("artworkUrl100"):
                            img_url = r["artworkUrl100"].replace("100x100bb", "600x600bb")
                            break
            except Exception:
                pass

        # 3. Try Deezer API (album or track)
        if not img_url:
            try:
                if alb_clean:
                    dz_q = f"{art_clean} {alb_clean}".strip()
                    deezer_url = f"https://api.deezer.com/search/album?q={urllib.parse.quote(dz_q)}&limit=5"
                    req = urllib.request.Request(deezer_url, headers={"User-Agent": "AntigravityMusicPlayer/1.3"})
                    with urllib.request.urlopen(req, timeout=5, context=ctx) as response:
                        payload = json.loads(response.read().decode("utf-8"))
                        for d in payload.get("data", []):
                            d_art = (d.get("artist") or {}).get("name", "") if isinstance(d.get("artist"), dict) else ""
                            if _artist_matches(d_art):
                                img_url = d.get("cover_xl") or d.get("cover_big") or d.get("cover_medium")
                                if img_url:
                                    break
                if not img_url and ttl_clean:
                    dz_q = f"{art_clean} {ttl_clean}".strip()
                    deezer_url = f"https://api.deezer.com/search/track?q={urllib.parse.quote(dz_q)}&limit=5"
                    req = urllib.request.Request(deezer_url, headers={"User-Agent": "AntigravityMusicPlayer/1.3"})
                    with urllib.request.urlopen(req, timeout=5, context=ctx) as response:
                        payload = json.loads(response.read().decode("utf-8"))
                        for d in payload.get("data", []):
                            d_art = (d.get("artist") or {}).get("name", "") if isinstance(d.get("artist"), dict) else ""
                            d_alb = d.get("album") or {}
                            if _artist_matches(d_art) and isinstance(d_alb, dict):
                                img_url = d_alb.get("cover_xl") or d_alb.get("cover_big") or d_alb.get("cover_medium")
                                if img_url:
                                    break
            except Exception:
                pass

        # 4. Try MusicBrainz Cover Art Archive
        if not img_url and alb_clean and art_clean:
            try:
                mb_q = urllib.parse.quote(f'artist:"{art_clean}" AND release:"{alb_clean}"')
                mb_url = f"https://musicbrainz.org/ws/2/release/?query={mb_q}&fmt=json&limit=1"
                req = urllib.request.Request(mb_url, headers={"User-Agent": "AntigravityMusicPlayer/1.3 (contact@example.com)"})
                with urllib.request.urlopen(req, timeout=5, context=ctx) as response:
                    payload = json.loads(response.read().decode("utf-8"))
                    releases = payload.get("releases", [])
                    if releases and "id" in releases[0]:
                        mbid = releases[0]["id"]
                        img_url = f"https://coverartarchive.org/release/{mbid}/front-500.jpg"
            except Exception:
                pass

        if img_url:
            cls._load_url_cache()
            cls._url_cache[key] = img_url
            cls._save_url_cache()

        return img_url

    @classmethod
    def fetch_online_artwork(cls, artist: str, album: str, title: Optional[str] = None) -> Tuple[Optional[str], Optional[str]]:
        """
        Searches music databases for direct high-resolution cover image URL and downloads the file.
        Returns (local_cached_file_path, direct_web_image_url).
        """
        key, safe_name = cls._build_cache_identity(artist, album, title)
        if not key or not safe_name:
            return None, None

        cache_folder = cls.get_cache_directory()
        cached_target = os.path.join(cache_folder, safe_name)

        image_url = cls.get_online_image_url(artist, album, title)

        if os.path.isfile(cached_target) and not is_polluted_art_path(cached_target):
            return cached_target, image_url

        if image_url:
            try:
                import ssl
                ctx = ssl.create_default_context()
                ctx.check_hostname = False
                ctx.verify_mode = ssl.CERT_NONE
                dl_req = urllib.request.Request(
                    image_url,
                    headers={"User-Agent": "AntigravityMusicPlayer/1.3"}
                )
                with urllib.request.urlopen(dl_req, timeout=8, context=ctx) as dl_resp:
                    img_data = dl_resp.read()
                    if len(img_data) > 1024:
                        with open(cached_target, "wb") as f:
                            f.write(img_data)
                        return cached_target, image_url
            except Exception:
                pass

        return None, image_url

    @classmethod
    def resolve_artwork(cls, meta: AudioMetadata, enable_online_download: bool = True) -> bool:
        """
        Attempts to resolve album artwork for a song without assigning unrelated shared images.
        """
        # Sanitize any existing polluted path first
        if meta.album_art_path and is_polluted_art_path(meta.album_art_path):
            meta.album_art_path = None
            # Only keep has_album_art if embedded art actually exists; caller/extractor sets embedded flag
            meta.has_album_art = False

        # 1. If valid local artwork file already exists on disk
        if meta.has_album_art and meta.album_art_path and not is_polluted_art_path(meta.album_art_path):
            if not meta.album_art_web_url:
                web_url = cls.get_cached_image_url(meta.artist, meta.album, meta.title)
                if web_url:
                    meta.album_art_web_url = web_url
                    meta.album_art_html_link = f'<a href="{web_url}" target="_blank" download="cover.jpg">Download Album Art Image</a>'
                else:
                    file_uri = f"file:///{os.path.abspath(meta.album_art_path).replace(os.sep, '/')}"
                    meta.album_art_html_link = f'<a href="{file_uri}" target="_blank" download="cover.jpg">Download Album Art Image</a>'
            return True

        # 2. Check dedicated local folder / track-specific image
        local_art = cls.find_local_artwork(meta.file_path, album=meta.album)
        if local_art:
            meta.has_album_art = True
            meta.album_art_path = local_art
            if "album_art" in meta.missing_fields:
                meta.missing_fields.remove("album_art")
            meta.has_incomplete_metadata = len(meta.missing_fields) > 0
            file_uri = f"file:///{os.path.abspath(local_art).replace(os.sep, '/')}"
            meta.album_art_html_link = f'<a href="{file_uri}" target="_blank" download="cover.jpg">Download Album Art Image</a>'
            return True

        # 3. Check VLC cache (only when both artist & album are genuinely known)
        vlc_art = cls.find_vlc_cached_art(meta.artist, meta.album)
        if vlc_art:
            meta.has_album_art = True
            meta.album_art_path = vlc_art
            if "album_art" in meta.missing_fields:
                meta.missing_fields.remove("album_art")
            meta.has_incomplete_metadata = len(meta.missing_fields) > 0
            file_uri = f"file:///{os.path.abspath(vlc_art).replace(os.sep, '/')}"
            meta.album_art_html_link = f'<a href="{file_uri}" target="_blank" download="cover.jpg">Download Album Art Image</a>'
            return True

        # 4. Check URL cache
        if not meta.album_art_web_url and (not is_unknown_value(meta.artist) or not is_unknown_value(meta.title)):
            cached_url = cls.get_cached_image_url(meta.artist, meta.album, meta.title)
            if cached_url:
                meta.album_art_web_url = cached_url
                meta.album_art_html_link = f'<a href="{cached_url}" target="_blank" download="cover.jpg">Download Album Art Image</a>'

        # 5. Online search & direct image download (works for both Album tracks AND Singles via artist + title)
        if enable_online_download and (not is_unknown_value(meta.artist) or not is_unknown_value(meta.title)):
            cached_art, web_url = cls.fetch_online_artwork(meta.artist, meta.album, meta.title)
            if web_url:
                meta.album_art_web_url = web_url
                meta.album_art_html_link = f'<a href="{web_url}" target="_blank" download="cover.jpg">Download Album Art Image</a>'
            if cached_art:
                meta.has_album_art = True
                meta.album_art_path = cached_art
                if "album_art" in meta.missing_fields:
                    meta.missing_fields.remove("album_art")
                meta.has_incomplete_metadata = len(meta.missing_fields) > 0
                return True

        return False
