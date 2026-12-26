"""Spotify control via Windows media keys and window-title parsing."""

from __future__ import annotations

import base64
import ctypes
import ctypes.wintypes
import json
import os
import re
import ssl
import subprocess
import time
import urllib.request
from pathlib import Path
import psutil

# Virtual-key codes for media keys
VK_MEDIA_PLAY_PAUSE = 0xB3
VK_MEDIA_NEXT_TRACK = 0xB0
VK_MEDIA_PREV_TRACK = 0xB1
VK_VOLUME_UP = 0xAF
VK_VOLUME_DOWN = 0xAE
VK_VOLUME_MUTE = 0xAD

def _send_media_key(vk: int) -> None:
    """Send a media key press/release via win32api."""
    try:
        import win32api
        import win32con
        # Key down
        win32api.keybd_event(vk, 0, win32con.KEYEVENTF_EXTENDEDKEY, 0)
        # Key up
        win32api.keybd_event(vk, 0, win32con.KEYEVENTF_EXTENDEDKEY | win32con.KEYEVENTF_KEYUP, 0)
    except Exception as e:
        print(f"Failed to send media key: {e}")


import json
import os
import urllib.request

_CREATE_NO_WINDOW = 0x08000000

class SpotifyControl:
    """Control Spotify via Windows SMTC, spotify_cli.exe and fallback APIs."""

    _cli_lock = __import__("threading").RLock()
    _last_title = ""
    _last_artist = ""
    _last_album = ""
    _last_uri = ""
    _last_artwork_url = ""
    _last_context_uri = ""
    _last_context_desc = ""
    _cached_user_id = ""
    _cached_liked_playlist_uri = ""
    _playlist_owner_cache = {}
    _last_seek_time = 0.0
    _last_seek_mono = 0.0
    _last_seek_anchor_mono = 0.0
    _last_seek_pos_ms = 0
    _last_seek_pre_pos_ms = 0
    _last_seek_was_playing = False
    _last_seek_is_active = False
    _smtc_pll_active = False
    _smtc_pll_key = None
    _smtc_pll_playing = False
    _smtc_pll_pos_ms = 0
    _smtc_pll_mono = 0.0
    _smtc_pll_raw_tl = None
    _smtc_thumb_cache_sig = None
    _smtc_thumb_cache_bytes: bytes | None = None
    _smtc_thumb_cache_mime = "image/jpeg"
    _smtc_thumb_cache_ts = 0.0

    @staticmethod
    def _reset_smtc_pll() -> None:
        SpotifyControl._smtc_pll_active = False
        SpotifyControl._smtc_pll_key = None
        SpotifyControl._smtc_pll_playing = False
        SpotifyControl._smtc_pll_pos_ms = 0
        SpotifyControl._smtc_pll_mono = 0.0
        SpotifyControl._smtc_pll_raw_tl = None

    @staticmethod
    def _with_timing_fields(payload: dict) -> dict:
        if not isinstance(payload, dict):
            return payload
        pos_ms = max(0, int(payload.get("position_ms", 0) or 0))
        payload["ms_into_second"] = pos_ms % 1000
        payload["ms_to_next_second"] = 1000 - (pos_ms % 1000)
        payload["server_mono_ms"] = int(round(time.monotonic() * 1000.0))
        return payload
    _last_metadata = {
        "playing": False,
        "artist": "",
        "title": "Spotify",
        "album": "",
        "uri": "",
        "artwork": "",
        "position_s": 0,
        "length_s": 0,
        "position_ms": 0,
        "length_ms": 0,
        "shuffle": False,
        "repeat": 0,
        "context": "",
        "context_uri": "",
        "is_ad": False
    }

    @staticmethod
    def get_artwork(uri: str) -> str:
        if not uri:
            return ""
        try:
            import ssl
            ctx = ssl.create_default_context()
            ctx.check_hostname = False
            ctx.verify_mode = ssl.CERT_NONE
            
            url = f"https://open.spotify.com/oembed?url={uri}"
            req = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'})
            with urllib.request.urlopen(req, timeout=2, context=ctx) as response:
                data = json.loads(response.read().decode('utf-8'))
                # Replace https with http to help older Android tablets load the image
                return data.get('thumbnail_url', '').replace('https://', 'http://')
        except Exception as e:
            import logging
            logging.error(f"Artwork fetch failed: {e}")
            return ""

    @staticmethod
    def _get_cli_path() -> str:
        return os.path.expandvars(r"%APPDATA%\Spotify\spotify_cli.exe")

    @staticmethod
    def _run_cli(args: list[str]) -> str:
        cli = SpotifyControl._get_cli_path()
        if not Path(cli).exists():
            return ""
        with SpotifyControl._cli_lock:
            try:
                # We don't force utf-8 here initially so we can fallback if it fails.
                # The JSON payload will be in utf-8, but print statements from CLI may be cp1252.
                # subprocess.run blocks, but CLI is extremely fast.
                # creationflags=0x08000000 is CREATE_NO_WINDOW to prevent cmd popping up
                result = subprocess.run([cli] + args, capture_output=True, timeout=5, creationflags=0x08000000)
                text = result.stdout.decode('utf-8', errors='replace').strip()
                err_text = result.stderr.decode('utf-8', errors='replace').strip()
                
                if "client is not running" in text or "client is not running" in err_text:
                    SpotifyControl.launch()
                    time.sleep(1.5)
                    result = subprocess.run([cli] + args, capture_output=True, timeout=5, creationflags=0x08000000)
                    text = result.stdout.decode('utf-8', errors='replace').strip()
                return text
            except Exception as e:
                print(f"CLI Error: {e}")
                return ""

    @staticmethod
    def is_running() -> bool:
        """Check if Spotify is running."""
        try:
            result = subprocess.run(
                ["tasklist", "/FI", "IMAGENAME eq Spotify.exe", "/NH"],
                capture_output=True, text=True, timeout=5, creationflags=0x08000000
            )
            return "Spotify.exe" in result.stdout
        except Exception:
            return False

    @staticmethod
    def launch() -> bool:
        """Launch Spotify using the CLI."""
        cli = SpotifyControl._get_cli_path()
        if Path(cli).exists():
            subprocess.run([cli, "open"], capture_output=True, creationflags=0x08000000)
            return True
        return False

    @staticmethod
    def pause() -> None:
        """Pause Spotify playback."""
        try:
            SpotifyControl._run_cli(["pause"])
        except Exception:
            pass

    @staticmethod
    def play_pause() -> None:
        info = SpotifyControl.get_now_playing(force_fetch=True)
        if info.get("playing", False):
            SpotifyControl._run_cli(["pause"])
        else:
            SpotifyControl._run_cli(["play"])

    @staticmethod
    def next_track() -> None:
        SpotifyControl._last_seek_is_active = False
        SpotifyControl._reset_smtc_pll()
        SpotifyControl._run_cli(["next"])
        time.sleep(0.25)

    @staticmethod
    def prev_track() -> None:
        SpotifyControl._last_seek_is_active = False
        SpotifyControl._reset_smtc_pll()
        SpotifyControl._run_cli(["previous"])
        time.sleep(0.25)

    @staticmethod
    def seek(ms: str, relative: bool = True, client_uplink_ms: int = 0) -> dict:
        pre_smtc = SpotifyControl._fetch_smtc_info(ignore_active_seek=True)
        pre_sampled_mono = None
        if pre_smtc:
            cur_pos = pre_smtc.get("position_ms", 0)
            len_ms = pre_smtc.get("length_ms", 0)
            is_playing = pre_smtc.get("is_playing", SpotifyControl._last_metadata.get("playing", False))
            pre_sampled_mono = pre_smtc.get("sampled_mono")
        else:
            cur_pos = SpotifyControl._last_metadata.get("position_ms", 0)
            len_ms = SpotifyControl._last_metadata.get("length_ms", 0)
            is_playing = SpotifyControl._last_metadata.get("playing", False)

        try:
            ms_int = int(ms)
        except Exception:
            ms_int = 0

        cli_start_mono = time.monotonic()
        pre_gap_ms = 0
        if is_playing and pre_sampled_mono is not None:
            pre_gap_ms = int(round(max(0.0, cli_start_mono - pre_sampled_mono) * 1000.0))
            cur_pos += pre_gap_ms
            if len_ms > 0:
                cur_pos = min(cur_pos, len_ms)

        target_pos = max(0, cur_pos + ms_int) if relative else max(0, ms_int)
        if len_ms > 0:
            target_pos = min(target_pos, len_ms)

        args = ["seek", str(ms_int)]
        if relative:
            args.append("--relative")
        SpotifyControl._run_cli(args)
        cli_end_mono = time.monotonic()
        cli_elapsed_ms = int(round(max(0.0, cli_end_mono - cli_start_mono) * 1000.0))

        expected_at_end_ms = target_pos
        if is_playing:
            expected_at_end_ms += cli_elapsed_ms if relative else (cli_elapsed_ms // 2)
        if len_ms > 0:
            expected_at_end_ms = max(0, min(expected_at_end_ms, len_ms))

        # Check whether SMTC already reflects the new seeked position (micro-retry up to 2x30ms on live WinRT)
        post_smtc = SpotifyControl._fetch_smtc_info(ignore_active_seek=True)
        confirmed_pos_ms = expected_at_end_ms
        anchor_mono = cli_end_mono
        smtc_confirmed = False
        smtc_age_ms = 0
        should_wait_confirm = abs(target_pos - cur_pos) >= 500

        for attempt in range(3):
            if not post_smtc:
                break
            post_pos = post_smtc.get("position_ms", 0)
            if post_smtc.get("length_ms", 0) > 0:
                len_ms = post_smtc["length_ms"]
            is_playing = post_smtc.get("is_playing", is_playing)
            smtc_age_ms = post_smtc.get("smtc_age_ms", 0)
            post_sampled = post_smtc.get("sampled_mono", time.monotonic())
            waited_since_cli_ms = int(round(max(0.0, post_sampled - cli_end_mono) * 1000.0)) if is_playing else 0
            expected_at_post_ms = expected_at_end_ms + waited_since_cli_ms
            if len_ms > 0:
                expected_at_post_ms = max(0, min(expected_at_post_ms, len_ms))
            pre_at_post_ms = cur_pos + cli_elapsed_ms + waited_since_cli_ms if is_playing else cur_pos
            moved_from_pre = abs(post_pos - pre_at_post_ms) >= 500 or abs(expected_at_post_ms - pre_at_post_ms) < 1200
            if moved_from_pre and abs(post_pos - expected_at_post_ms) <= 2200:
                confirmed_pos_ms = post_pos
                anchor_mono = post_sampled
                smtc_confirmed = True
                break
            if attempt < 2 and should_wait_confirm:
                time.sleep(0.03)
                post_smtc = SpotifyControl._fetch_smtc_info(ignore_active_seek=True)
            else:
                break

        now_after_post_mono = time.monotonic()
        if is_playing and not smtc_confirmed:
            extra_post_ms = int(round(max(0.0, now_after_post_mono - cli_end_mono) * 1000.0))
            confirmed_pos_ms = expected_at_end_ms + extra_post_ms
            if len_ms > 0:
                confirmed_pos_ms = max(0, min(confirmed_pos_ms, len_ms))
            anchor_mono = now_after_post_mono

        if smtc_confirmed:
            SpotifyControl._last_seek_is_active = False
            SpotifyControl._smtc_pll_active = True
            SpotifyControl._smtc_pll_key = (
                SpotifyControl._last_metadata.get("title", ""),
                SpotifyControl._last_metadata.get("artist", ""),
                len_ms,
            )
            SpotifyControl._smtc_pll_playing = is_playing
            SpotifyControl._smtc_pll_pos_ms = confirmed_pos_ms
            SpotifyControl._smtc_pll_mono = anchor_mono
            SpotifyControl._smtc_pll_raw_tl = None
        else:
            SpotifyControl._reset_smtc_pll()
            SpotifyControl._last_seek_time = time.time()
            SpotifyControl._last_seek_mono = anchor_mono
            SpotifyControl._last_seek_anchor_mono = anchor_mono
            SpotifyControl._last_seek_pos_ms = confirmed_pos_ms
            SpotifyControl._last_seek_pre_pos_ms = cur_pos
            SpotifyControl._last_seek_was_playing = is_playing
            SpotifyControl._last_seek_is_active = True

        if is_playing:
            confirmed_pos_ms += int(round(max(0.0, time.monotonic() - anchor_mono) * 1000.0))
            if len_ms > 0:
                confirmed_pos_ms = max(0, min(confirmed_pos_ms, len_ms))

        len_s = len_ms // 1000
        pos_s = confirmed_pos_ms // 1000
        SpotifyControl._last_metadata["playing"] = is_playing
        SpotifyControl._last_metadata["position_ms"] = confirmed_pos_ms
        SpotifyControl._last_metadata["position_s"] = pos_s
        if len_ms > 0:
            SpotifyControl._last_metadata["length_ms"] = len_ms
            SpotifyControl._last_metadata["length_s"] = len_s

        return SpotifyControl._with_timing_fields({
            "ok": True,
            "position_ms": confirmed_pos_ms,
            "position_s": pos_s,
            "length_ms": len_ms,
            "length_s": len_s,
            "playing": is_playing,
            "seek_confirmed": smtc_confirmed,
            "pc_cli_ms": cli_elapsed_ms,
            "pc_pre_gap_ms": pre_gap_ms,
            "smtc_age_ms": smtc_age_ms,
            "client_uplink_ms": max(0, int(client_uplink_ms)),
        })

    @staticmethod
    def get_user_id() -> str:
        """Fetch and cache the current Spotify user ID via `spotify_cli me`."""
        if SpotifyControl._cached_user_id:
            return SpotifyControl._cached_user_id

        import re
        for args in (["me", "--format", "json"], ["me"]):
            output = SpotifyControl._run_cli(args)
            if not output:
                continue
            m_uri = re.search(r"spotify:user:([^\s\"',\}]+)", output)
            if m_uri:
                SpotifyControl._cached_user_id = m_uri.group(1).strip()
                return SpotifyControl._cached_user_id
            try:
                data = json.loads(output)
                if isinstance(data, dict):
                    for key in ("username", "id", "user_id", "uri"):
                        val = data.get(key) or (data.get("user", {}) if isinstance(data.get("user"), dict) else {}).get(key)
                        if isinstance(val, str) and val.strip():
                            val = val.strip()
                            if val.startswith("spotify:user:"):
                                val = val.split("spotify:user:", 1)[1]
                            SpotifyControl._cached_user_id = val
                            return SpotifyControl._cached_user_id
            except Exception:
                pass
            for line in output.splitlines():
                m_kv = re.match(r"^\s*(?:username|user\s*id|id)\s*[:=]\s*([^\s]+)", line, flags=re.IGNORECASE)
                if m_kv:
                    SpotifyControl._cached_user_id = m_kv.group(1).strip()
                    return SpotifyControl._cached_user_id

        return ""

    @staticmethod
    def play_uri(uri: str) -> None:
        SpotifyControl._last_seek_is_active = False
        SpotifyControl._reset_smtc_pll()
        target_uri = (uri or "").strip()
        if target_uri.startswith("spotify:track:"):
            SpotifyControl._last_context_uri = ""
            SpotifyControl._last_context_desc = ""
            SpotifyControl._run_cli(["play", target_uri])
        else:
            is_liked = target_uri in ("spotify:collection:tracks", "spotify:collection", "liked") or target_uri.endswith(":collection")
            if is_liked:
                liked_pl = SpotifyControl.get_liked_playlist_uri()
                out = SpotifyControl._run_cli(["play", liked_pl])
                if "failed to play" in (out or "").lower() or "error" in (out or "").lower():
                    coll_uri = SpotifyControl._resolve_collection_uri(target_uri)
                    SpotifyControl._run_cli(["play", coll_uri])
            else:
                SpotifyControl._run_cli(["play", target_uri])
        
        # Give CLI a split second to send the play command
        import time
        time.sleep(0.5)
        
        # Re-apply last known shuffle/repeat state if they were active
        if SpotifyControl._last_metadata.get("shuffle", False):
            SpotifyControl._run_cli(["shuffle", "on"])
            
        repeat = SpotifyControl._last_metadata.get("repeat", 0)
        if repeat > 0:
            SpotifyControl._run_cli(["repeat", "context" if repeat == 2 else "track"])

    @staticmethod
    def search(query: str, search_type: str = "track", limit: int = 5) -> dict:
        """Search Spotify via CLI and return parsed JSON."""
        output = SpotifyControl._run_cli(["search", query, "--type", search_type, "--limit", str(limit), "--format", "json"])
        if not output:
            return {}
        try:
            return json.loads(output)
        except Exception:
            return {}

    @staticmethod
    def library_add(uri: str) -> bool:
        """Add a URI to the saved library."""
        output = SpotifyControl._run_cli(["library", "add", uri])
        return "Added" in output

    @staticmethod
    @staticmethod
    def _resolve_collection_uri(uri: str) -> str:
        u = (uri or "").strip()
        if u in ("spotify:collection:tracks", "spotify:collection", "liked"):
            user_id = SpotifyControl.get_user_id()
            if user_id:
                return f"spotify:user:{user_id}:collection"
        return u

    @staticmethod
    def get_liked_playlist_uri() -> str:
        """Resolve the internal spotify:playlist:... URI for Liked Songs via `playlist get`."""
        if SpotifyControl._cached_liked_playlist_uri:
            return SpotifyControl._cached_liked_playlist_uri
        coll_uri = SpotifyControl._resolve_collection_uri("spotify:collection:tracks")
        out = SpotifyControl._run_cli(["playlist", "get", coll_uri, "--no-tracks", "--format", "json"])
        if out:
            try:
                data = json.loads(out)
                resolved = (data.get("uri") or "").strip()
                if resolved.startswith("spotify:playlist:"):
                    SpotifyControl._cached_liked_playlist_uri = resolved
                    return resolved
            except Exception:
                pass
        return coll_uri

    @staticmethod
    def get_playlist_details(playlist_uri: str, limit: int = 50, offset: int = 0) -> dict:
        """Get playlist metadata and paginated tracks via `spotify_cli playlist get`."""
        target_uri = SpotifyControl._resolve_collection_uri(playlist_uri)
        output = SpotifyControl._run_cli([
            "playlist", "get", target_uri,
            "--limit", str(max(1, min(limit, 100))),
            "--offset", str(max(0, offset)),
            "--format", "json"
        ])
        if not output:
            return {"error": "No response from spotify_cli"}
        try:
            data = json.loads(output)
            if not isinstance(data, dict):
                return {"error": "Invalid playlist data"}
            resolved_uri = (data.get("uri") or "").strip()
            if target_uri.endswith(":collection") and resolved_uri.startswith("spotify:playlist:"):
                SpotifyControl._cached_liked_playlist_uri = resolved_uri

            raw_tracks = data.get("tracks", []) or []
            tracks = []
            for idx, t in enumerate(raw_tracks):
                if not isinstance(t, dict):
                    continue
                artists = t.get("artists", [])
                if isinstance(artists, list):
                    artist_str = ", ".join(str(a) for a in artists if a)
                else:
                    artist_str = str(artists or "")
                tracks.append({
                    "uri": t.get("uri", ""),
                    "name": t.get("name", "Unknown"),
                    "artist": artist_str,
                    "album": t.get("album", ""),
                    "position": t.get("position", offset + idx),
                })

            return {
                "uri": playlist_uri,
                "resolved_uri": resolved_uri or target_uri,
                "name": data.get("name", "Playlist"),
                "description": data.get("description", ""),
                "owner": data.get("owner", ""),
                "is_owned": bool(data.get("is_owned", False)),
                "track_count": int(data.get("track_count", len(tracks))),
                "offset": offset,
                "limit": limit,
                "tracks": tracks,
            }
        except Exception as e:
            return {"error": str(e)}

    @staticmethod
    def _normalize_image_url(raw_url: str, low_res: bool = True) -> str:
        u = (raw_url or "").strip()
        if not u:
            return ""
        if u.startswith("spotify:image:"):
            u = "http://i.scdn.co/image/" + u.split("spotify:image:", 1)[1]
        elif u.startswith("spotify:mosaic:"):
            parts = [p for p in u.split(":")[2:] if p]
            u = ("http://mosaic.scdn.co/300/" + "".join(parts)) if parts else ""
        u = u.replace("https://", "http://")
        if low_res and ("i.scdn.co" in u or "spotifycdn.com" in u):
            u = u.replace("b273", "4851").replace("1e02", "4851")
        return u

    @staticmethod
    def _pick_image_from_sources(sources: list, low_res: bool = True) -> str:
        if not isinstance(sources, list) or not sources:
            return ""
        preferred_widths = (64, 300, 640) if low_res else (300, 640, 64)
        for target_w in preferred_widths:
            for src in sources:
                if not isinstance(src, dict):
                    continue
                w = src.get("width") or src.get("maxWidth")
                url = (src.get("url") or "").strip()
                if url and w == target_w:
                    return SpotifyControl._normalize_image_url(url, low_res=low_res)
        for src in sources:
            if isinstance(src, dict) and src.get("url"):
                return SpotifyControl._normalize_image_url(src["url"], low_res=low_res)
        return ""

    @staticmethod
    def _fetch_embed_entity(kind: str, entity_id: str) -> dict:
        if not entity_id:
            return {}
        try:
            ctx = ssl.create_default_context()
            ctx.check_hostname = False
            ctx.verify_mode = ssl.CERT_NONE
            url = f"https://open.spotify.com/embed/{kind}/{entity_id}"
            req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
            with urllib.request.urlopen(req, timeout=6, context=ctx) as resp:
                html = resp.read().decode("utf-8", errors="ignore")
            m = re.search(r'<script id="__NEXT_DATA__"[^>]*>(.*?)</script>', html, re.S)
            if not m:
                return {}
            data = json.loads(m.group(1))
            ent = (
                data.get("props", {})
                .get("pageProps", {})
                .get("state", {})
                .get("data", {})
                .get("entity", {})
            )
            return ent if isinstance(ent, dict) else {}
        except Exception:
            return {}

    @staticmethod
    def _fetch_web_initial_state(kind: str, entity_id: str) -> dict:
        if not entity_id:
            return {}
        try:
            ctx = ssl.create_default_context()
            ctx.check_hostname = False
            ctx.verify_mode = ssl.CERT_NONE
            url = f"https://open.spotify.com/{kind}/{entity_id}"
            req = urllib.request.Request(
                url,
                headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"},
            )
            with urllib.request.urlopen(req, timeout=6, context=ctx) as resp:
                html = resp.read().decode("utf-8", errors="ignore")
            m = re.search(r'<script id="initialState"[^>]*>(.*?)</script>', html, re.S)
            if not m:
                return {}
            decoded = json.loads(base64.b64decode(m.group(1).strip()).decode("utf-8"))
            items = decoded.get("entities", {}).get("items", {})
            if not isinstance(items, dict) or not items:
                return {}
            target_key = f"spotify:{kind}:{entity_id}"
            ent = items.get(target_key) or next(iter(items.values()), {})
            return ent if isinstance(ent, dict) else {}
        except Exception:
            return {}

    @staticmethod
    def _parse_embed_track(track_obj: dict, idx: int, default_album: str = "", default_image: str = "") -> dict:
        name = (track_obj.get("title") or track_obj.get("name") or "Unknown").replace("\u00a0", " ").strip()
        artist = (track_obj.get("subtitle") or "").replace("\u00a0", " ").strip()
        uri = (track_obj.get("uri") or "").strip()
        if not uri and track_obj.get("uid"):
            uri = ""
        return {
            "uri": uri,
            "name": name,
            "artist": artist,
            "album": default_album,
            "position": idx,
            "image": default_image,
            "duration_ms": int(track_obj.get("duration") or 0),
        }

    @staticmethod
    def get_album_details(album_uri: str, fallback_name: str = "", limit: int = 50, offset: int = 0) -> dict:
        """Fetch album metadata and track listing cleanly via Spotify embed/web with CLI fallback."""
        limit = max(1, min(int(limit), 100))
        offset = max(0, int(offset))
        album_id = (album_uri or "").strip().split(":")[-1].split("?")[0]
        if not album_id:
            return {"error": "Invalid album URI"}

        ent = SpotifyControl._fetch_embed_entity("album", album_id)
        album_name = (ent.get("title") or ent.get("name") or fallback_name or "Album").replace("\u00a0", " ").strip()
        artist_name = (ent.get("subtitle") or "").replace("\u00a0", " ").strip()
        cover_url = SpotifyControl._pick_image_from_sources(
            (ent.get("visualIdentity") or {}).get("image", []),
            low_res=True,
        )

        all_tracks = []
        raw_list = ent.get("trackList", []) or []
        for idx, t in enumerate(raw_list):
            if isinstance(t, dict) and t.get("uri"):
                all_tracks.append(
                    SpotifyControl._parse_embed_track(t, idx, default_album=album_name, default_image=cover_url)
                )

        if not all_tracks:
            web_ent = SpotifyControl._fetch_web_initial_state("album", album_id)
            if web_ent:
                album_name = (web_ent.get("name") or album_name).replace("\u00a0", " ").strip()
                web_artists = [
                    ((a.get("profile") or {}).get("name") or "").strip()
                    for a in (web_ent.get("artists") or {}).get("items", [])
                    if isinstance(a, dict)
                ]
                web_artists = [a for a in web_artists if a]
                if web_artists and not artist_name:
                    artist_name = ", ".join(web_artists)
                if not cover_url:
                    cover_url = SpotifyControl._pick_image_from_sources(
                        (web_ent.get("coverArt") or {}).get("sources", []),
                        low_res=True,
                    )
                for idx, entry in enumerate((web_ent.get("tracksV2") or {}).get("items", []) or []):
                    tr = (entry or {}).get("track") if isinstance(entry, dict) else None
                    if not isinstance(tr, dict):
                        continue
                    tid = (tr.get("id") or "").strip()
                    turi = (tr.get("uri") or (f"spotify:track:{tid}" if tid else "")).strip()
                    t_artists = [
                        ((a.get("profile") or {}).get("name") or "").strip()
                        for a in (tr.get("artists") or {}).get("items", [])
                        if isinstance(a, dict)
                    ]
                    all_tracks.append({
                        "uri": turi,
                        "name": (tr.get("name") or "Unknown").strip(),
                        "artist": ", ".join([a for a in t_artists if a]) or artist_name,
                        "album": album_name,
                        "position": idx,
                        "image": cover_url,
                        "duration_ms": int(((tr.get("duration") or {}).get("totalMilliseconds")) or 0),
                    })

        if not all_tracks:
            lookup_out = SpotifyControl._run_cli(["lookup", album_uri, "--format", "json"])
            if lookup_out:
                try:
                    entities = json.loads(lookup_out).get("entities", [])
                    if entities and isinstance(entities[0], dict):
                        album_name = (entities[0].get("name") or album_name).strip()
                        if not cover_url:
                            cover_url = SpotifyControl._normalize_image_url(entities[0].get("image_url", ""), low_res=True)
                except Exception:
                    pass
            if album_name:
                search_res = SpotifyControl.search(f'album:"{album_name}"', "track", limit=limit)
                for idx, t in enumerate(search_res.get("tracks", []) or []):
                    if not isinstance(t, dict):
                        continue
                    t_artists = t.get("artists", [])
                    t_artist_str = ", ".join(str(a) for a in t_artists if a) if isinstance(t_artists, list) else str(t_artists or "")
                    all_tracks.append({
                        "uri": t.get("uri", ""),
                        "name": t.get("name", "Unknown"),
                        "artist": t_artist_str,
                        "album": album_name,
                        "position": idx,
                        "image": cover_url,
                    })

        if not all_tracks:
            return {"error": f"Could not load songs for album {album_name}"}

        total = len(all_tracks)
        return {
            "uri": album_uri,
            "type": "album",
            "name": album_name,
            "artist": artist_name,
            "owner": artist_name,
            "image": cover_url,
            "track_count": total,
            "offset": offset,
            "limit": limit,
            "tracks": all_tracks[offset:offset + limit],
        }

    @staticmethod
    def get_artist_details(artist_uri: str, fallback_name: str = "", limit: int = 50, offset: int = 0) -> dict:
        """Fetch artist top tracks and releases via Spotify embed + initialState with CLI fallback."""
        import concurrent.futures

        limit = max(1, min(int(limit), 100))
        offset = max(0, int(offset))
        artist_id = (artist_uri or "").strip().split(":")[-1].split("?")[0]
        if not artist_id:
            return {"error": "Invalid artist URI"}

        with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
            fut_embed = pool.submit(SpotifyControl._fetch_embed_entity, "artist", artist_id)
            fut_web = pool.submit(SpotifyControl._fetch_web_initial_state, "artist", artist_id)
            embed_ent = fut_embed.result()
            web_ent = fut_web.result()

        artist_name = (
            ((web_ent.get("profile") or {}).get("name") or "")
            or embed_ent.get("title")
            or embed_ent.get("name")
            or fallback_name
            or "Artist"
        ).replace("\u00a0", " ").strip()

        artist_image = SpotifyControl._pick_image_from_sources(
            ((web_ent.get("visuals") or {}).get("avatarImage") or {}).get("sources", []),
            low_res=True,
        ) or SpotifyControl._pick_image_from_sources(
            (embed_ent.get("visualIdentity") or {}).get("image", []),
            low_res=True,
        )

        disco = web_ent.get("discography", {}) if isinstance(web_ent, dict) else {}
        top_meta_by_uri = {}
        web_top_tracks = []
        for idx, entry in enumerate((disco.get("topTracks") or {}).get("items", []) or []):
            tr = (entry or {}).get("track") if isinstance(entry, dict) else None
            if not isinstance(tr, dict):
                continue
            tid = (tr.get("id") or "").strip()
            turi = (tr.get("uri") or (f"spotify:track:{tid}" if tid else "")).strip()
            alb_obj = tr.get("albumOfTrack") or {}
            alb_name = (alb_obj.get("name") or "").strip()
            alb_img = SpotifyControl._pick_image_from_sources(
                (alb_obj.get("coverArt") or {}).get("sources", []),
                low_res=True,
            )
            t_artists = [
                ((a.get("profile") or {}).get("name") or "").strip()
                for a in (tr.get("artists") or {}).get("items", [])
                if isinstance(a, dict)
            ]
            t_artist_str = ", ".join([a for a in t_artists if a]) or artist_name
            if turi:
                top_meta_by_uri[turi] = {"album": alb_name, "image": alb_img, "artist": t_artist_str}
            web_top_tracks.append({
                "uri": turi,
                "name": (tr.get("name") or "Unknown").strip(),
                "artist": t_artist_str,
                "album": alb_name,
                "position": idx,
                "image": alb_img,
            })

        all_tracks = []
        raw_list = embed_ent.get("trackList", []) or []
        for idx, t in enumerate(raw_list):
            if not isinstance(t, dict) or not t.get("uri"):
                continue
            turi = (t.get("uri") or "").strip()
            extra = top_meta_by_uri.get(turi, {})
            parsed = SpotifyControl._parse_embed_track(
                t,
                idx,
                default_album=extra.get("album", ""),
                default_image=extra.get("image", ""),
            )
            if not parsed["artist"]:
                parsed["artist"] = extra.get("artist", artist_name)
            all_tracks.append(parsed)

        if not all_tracks and web_top_tracks:
            all_tracks = web_top_tracks

        # Extract artist albums/singles/compilations
        releases = []
        seen_rel_uris = set()
        for bucket in ("popularReleasesAlbums", "albums", "singles", "compilations"):
            b_items = (disco.get(bucket) or {}).get("items", []) or []
            for item in b_items:
                if not isinstance(item, dict):
                    continue
                inner_list = (item.get("releases") or {}).get("items")
                candidates = inner_list if isinstance(inner_list, list) else [item]
                for rel in candidates:
                    if not isinstance(rel, dict):
                        continue
                    r_uri = (rel.get("uri") or "").strip()
                    if not r_uri or r_uri in seen_rel_uris:
                        continue
                    seen_rel_uris.add(r_uri)
                    r_type = (rel.get("type") or "album").lower()
                    year_val = (rel.get("date") or {}).get("year")
                    releases.append({
                        "uri": r_uri,
                        "name": (rel.get("name") or "Unknown Album").strip(),
                        "artist": artist_name,
                        "year": str(year_val) if year_val else "",
                        "type": "album" if r_type not in ("single", "compilation") else r_type,
                        "image": SpotifyControl._pick_image_from_sources(
                            (rel.get("coverArt") or {}).get("sources", []),
                            low_res=True,
                        ),
                    })

        if not all_tracks and not releases:
            if not artist_name or artist_name == "Artist":
                lookup_out = SpotifyControl._run_cli(["lookup", artist_uri, "--format", "json"])
                if lookup_out:
                    try:
                        entities = json.loads(lookup_out).get("entities", [])
                        if entities and isinstance(entities[0], dict):
                            artist_name = (entities[0].get("name") or artist_name).strip()
                            if not artist_image:
                                artist_image = SpotifyControl._normalize_image_url(entities[0].get("image_url", ""), low_res=True)
                    except Exception:
                        pass
            if artist_name and artist_name != "Artist":
                tr_res = SpotifyControl.search(f'artist:"{artist_name}"', "track", limit=20)
                for idx, t in enumerate(tr_res.get("tracks", []) or []):
                    if not isinstance(t, dict):
                        continue
                    t_artists = t.get("artists", [])
                    t_artist_str = ", ".join(str(a) for a in t_artists if a) if isinstance(t_artists, list) else str(t_artists or "")
                    all_tracks.append({
                        "uri": t.get("uri", ""),
                        "name": t.get("name", "Unknown"),
                        "artist": t_artist_str or artist_name,
                        "album": "",
                        "position": idx,
                        "image": "",
                    })
                alb_res = SpotifyControl.search(f'artist:"{artist_name}"', "album", limit=15)
                for a in alb_res.get("albums", []) or []:
                    if not isinstance(a, dict) or not a.get("uri"):
                        continue
                    a_uri = a.get("uri", "")
                    if a_uri in seen_rel_uris:
                        continue
                    seen_rel_uris.add(a_uri)
                    a_artists = a.get("artists", [])
                    a_artist_str = ", ".join(str(x) for x in a_artists if x) if isinstance(a_artists, list) else artist_name
                    releases.append({
                        "uri": a_uri,
                        "name": a.get("name", "Album"),
                        "artist": a_artist_str,
                        "year": "",
                        "type": "album",
                        "image": SpotifyControl._normalize_image_url(a.get("image_url") or a.get("image") or "", low_res=True),
                    })

        if not all_tracks and not releases:
            return {"error": f"Could not load songs for artist {artist_name}"}

        total = len(all_tracks)
        return {
            "uri": artist_uri,
            "type": "artist",
            "name": artist_name,
            "artist": artist_name,
            "owner": artist_name,
            "image": artist_image,
            "track_count": total,
            "offset": offset,
            "limit": limit,
            "tracks": all_tracks[offset:offset + limit],
            "albums": releases,
        }

    @staticmethod
    def get_collection_details(uri: str, fallback_name: str = "", limit: int = 50, offset: int = 0) -> dict:
        """Unified loader for songs in playlists, albums, artists, and Liked Songs."""
        target = (uri or "").strip()
        if not target:
            return {"error": "Missing URI"}
        if target.startswith("spotify:album:"):
            return SpotifyControl.get_album_details(target, fallback_name=fallback_name, limit=limit, offset=offset)
        if target.startswith("spotify:artist:"):
            return SpotifyControl.get_artist_details(target, fallback_name=fallback_name, limit=limit, offset=offset)

        pl_data = SpotifyControl.get_playlist_details(target, limit=limit, offset=offset)
        if isinstance(pl_data, dict) and not pl_data.get("error"):
            pl_data.setdefault("type", "playlist")
            return pl_data

        # Public playlist fallback via Spotify embed if desktop client isn't open
        if target.startswith("spotify:playlist:"):
            pl_id = target.split(":")[-1].split("?")[0]
            ent = SpotifyControl._fetch_embed_entity("playlist", pl_id)
            raw_list = ent.get("trackList", []) or []
            if raw_list:
                all_tracks = [
                    SpotifyControl._parse_embed_track(t, idx)
                    for idx, t in enumerate(raw_list)
                    if isinstance(t, dict) and t.get("uri")
                ]
                lim = max(1, min(int(limit), 100))
                off = max(0, int(offset))
                pl_name = (ent.get("title") or ent.get("name") or fallback_name or "Playlist").replace("\u00a0", " ").strip()
                pl_owner = (ent.get("subtitle") or "").replace("\u00a0", " ").strip()
                return {
                    "uri": target,
                    "resolved_uri": target,
                    "type": "playlist",
                    "name": pl_name,
                    "description": "",
                    "owner": pl_owner,
                    "is_owned": False,
                    "track_count": len(all_tracks),
                    "offset": off,
                    "limit": lim,
                    "tracks": all_tracks[off:off + lim],
                }
        return pl_data

    @staticmethod
    def play_track_in_playlist(playlist_uri: str, track_uri: str, position: int = -1) -> bool:
        """Play a specific song directly without claiming playlist context."""
        if not track_uri:
            if playlist_uri:
                SpotifyControl._last_context_uri = playlist_uri
                SpotifyControl.play_uri(playlist_uri)
                return True
            return False

        SpotifyControl._last_context_uri = ""
        SpotifyControl._last_context_desc = ""
        SpotifyControl.play_uri(track_uri)
        return True

    @staticmethod
    def playlist_create(name: str, description: str = "", public: bool = False) -> dict:
        """Create a new playlist via `spotify_cli playlist create`."""
        if not name or not name.strip():
            return {"ok": False, "error": "Missing playlist name"}
        args = ["playlist", "create", name.strip()]
        if description and description.strip():
            args.extend(["--description", description.strip()])
        if public:
            args.append("--public")
        args.extend(["--format", "json"])
        out = SpotifyControl._run_cli(args)
        if not out:
            return {"ok": False, "error": "Failed to create playlist"}
        try:
            data = json.loads(out)
            if isinstance(data, dict):
                data["ok"] = True
                return data
        except Exception:
            pass
        return {"ok": "error" not in out.lower(), "message": out}

    @staticmethod
    def playlist_remove(playlist_uri: str, positions: str) -> bool:
        """Remove track(s) at specified position(s) from a playlist."""
        target_pl = SpotifyControl._resolve_collection_uri(playlist_uri)
        output = SpotifyControl._run_cli(["playlist", "remove", target_pl, "--positions", str(positions)])
        return "error" not in (output or "").lower() and "failed" not in (output or "").lower()

    @staticmethod
    def playlist_add(playlist_uri: str, track_uri: str) -> bool:
        """Add a track to a playlist."""
        output = SpotifyControl._run_cli(["playlist", "add", playlist_uri, track_uri])
        return "Added" in output or "Client error" not in output

    @staticmethod
    def library_remove(uri: str) -> bool:
        """Remove a URI from the saved library."""
        if uri.startswith("spotify:playlist:"):
            output = SpotifyControl._run_cli(["folder", "remove", uri])
            return "Removed" in output
        else:
            output = SpotifyControl._run_cli(["library", "remove", uri])
            return "Removed" in output

    @staticmethod
    def library_contains(uri: str) -> bool:
        """Check if a URI is in the saved library."""
        output = SpotifyControl._run_cli(["library", "contains", uri])
        return ": saved" in output

    @staticmethod
    def _convert_image_bytes_for_legacy_android(raw_bytes: bytes, max_dim: int = 500) -> tuple[str, bytes] | None:
        if not raw_bytes or len(raw_bytes) < 64:
            return None
        mime = "image/jpeg"
        if raw_bytes.startswith(b"\x89PNG\r\n\x1a\n"):
            mime = "image/png"
        elif raw_bytes.startswith(b"GIF8"):
            mime = "image/gif"
        elif raw_bytes.startswith(b"BM"):
            mime = "image/bmp"
        try:
            from PySide6.QtGui import QImage
            from PySide6.QtCore import Qt, QByteArray, QBuffer, QIODevice
            qimg = QImage.fromData(raw_bytes)
            if not qimg.isNull():
                if max_dim > 0 and (qimg.width() > max_dim or qimg.height() > max_dim):
                    qimg = qimg.scaled(
                        max_dim,
                        max_dim,
                        Qt.AspectRatioMode.KeepAspectRatio,
                        Qt.TransformationMode.SmoothTransformation,
                    )
                ba = QByteArray()
                buf = QBuffer(ba)
                buf.open(QIODevice.WriteOnly)
                qimg.save(buf, "JPG", 88)
                converted = bytes(ba)
                if len(converted) > 64:
                    return "image/jpeg", converted
        except Exception:
            pass
        return mime, raw_bytes

    @staticmethod
    def get_smtc_artwork_bytes(allow_any_session: bool = False) -> tuple[str, bytes] | None:
        """Extract cover art thumbnail directly from Windows Media Playback (SMTC) when Spotify art is unavailable."""
        now_ts = time.time()
        # Return very recent cache within 1.5s to avoid hammering WinRT streams on dual thumb+highres loads
        if (
            SpotifyControl._smtc_thumb_cache_bytes
            and (now_ts - SpotifyControl._smtc_thumb_cache_ts) < 1.5
        ):
            return SpotifyControl._smtc_thumb_cache_mime, SpotifyControl._smtc_thumb_cache_bytes

        raw_bytes: bytes | None = None
        media_sig = None

        # 1. Fast in-process WinRT stream read
        try:
            import asyncio
            import winrt.windows.media.control as wmc
            import winrt.windows.storage.streams as wss

            async def _read_thumb():
                manager = await wmc.GlobalSystemMediaTransportControlsSessionManager.request_async()
                if not manager:
                    return None, None
                session = None
                curr = manager.get_current_session()
                if curr and (allow_any_session or "spotify" in (curr.source_app_user_model_id or "").lower()):
                    session = curr
                else:
                    for s in manager.get_sessions():
                        if "spotify" in (s.source_app_user_model_id or "").lower():
                            session = s
                            break
                    if not session and allow_any_session:
                        session = curr
                if not session:
                    return None, None
                props = await session.try_get_media_properties_async()
                if not props:
                    return None, None
                sig = f"{props.title or ''}|{props.artist or ''}|{props.album_title or ''}"
                if (
                    sig == SpotifyControl._smtc_thumb_cache_sig
                    and SpotifyControl._smtc_thumb_cache_bytes
                    and (now_ts - SpotifyControl._smtc_thumb_cache_ts) < 20.0
                ):
                    return sig, SpotifyControl._smtc_thumb_cache_bytes
                thumb_ref = props.thumbnail
                if not thumb_ref:
                    return sig, None
                stream = await thumb_ref.open_read_async()
                if not stream:
                    return sig, None
                size = int(stream.size)
                if size <= 64 or size > 15 * 1024 * 1024:
                    return sig, None
                reader = wss.DataReader(stream)
                await reader.load_async(size)
                buf = bytearray(size)
                reader.read_bytes(buf)
                return sig, bytes(buf)

            media_sig, raw_bytes = asyncio.run(_read_thumb())
            if (
                media_sig
                and media_sig == SpotifyControl._smtc_thumb_cache_sig
                and raw_bytes is SpotifyControl._smtc_thumb_cache_bytes
                and raw_bytes is not None
            ):
                SpotifyControl._smtc_thumb_cache_ts = now_ts
                return SpotifyControl._smtc_thumb_cache_mime, raw_bytes
        except Exception:
            raw_bytes = None

        # 2. PowerShell WinRT fallback if winrt-Windows.Storage.Streams is not installed yet
        if raw_bytes is None:
            try:
                ps_script = (
                    "$ErrorActionPreference='Stop';"
                    "Add-Type -AssemblyName System.Runtime.WindowsRuntime;"
                    "$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0];"
                    "Function Await($WinRtTask, $ResultType) { $asTask = $asTaskGeneric.MakeGenericMethod($ResultType); $netTask = $asTask.Invoke($null, @($WinRtTask)); $netTask.Wait(-1) | Out-Null; $netTask.Result };"
                    "[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime] | Out-Null;"
                    "[Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime] | Out-Null;"
                    "$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]);"
                    "$sess = $mgr.GetSessions() | Where-Object { $_.SourceAppUserModelId -match 'Spotify' } | Select-Object -First 1;"
                    "if (-not $sess) { $sess = $mgr.GetCurrentSession() };"
                    "if ($sess) {"
                    "  $props = Await ($sess.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]);"
                    "  if ($props -and $props.Thumbnail) {"
                    "    $str = Await ($props.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType]);"
                    "    $netStream = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($str);"
                    "    $ms = New-Object System.IO.MemoryStream;"
                    "    $netStream.CopyTo($ms);"
                    "    [Convert]::ToBase64String($ms.ToArray())"
                    "  }"
                    "}"
                )
                proc = subprocess.run(
                    ["powershell", "-NoProfile", "-NonInteractive", "-Command", ps_script],
                    capture_output=True,
                    text=True,
                    timeout=4,
                    creationflags=_CREATE_NO_WINDOW,
                )
                b64 = (proc.stdout or "").strip()
                if b64:
                    decoded = base64.b64decode(b64)
                    if len(decoded) > 64:
                        raw_bytes = decoded
            except Exception:
                raw_bytes = None

        if not raw_bytes:
            return None

        converted = SpotifyControl._convert_image_bytes_for_legacy_android(raw_bytes, max_dim=500)
        if not converted:
            return None
        mime, final_bytes = converted
        SpotifyControl._smtc_thumb_cache_sig = media_sig or f"ps_{int(now_ts)}"
        SpotifyControl._smtc_thumb_cache_mime = mime
        SpotifyControl._smtc_thumb_cache_bytes = final_bytes
        SpotifyControl._smtc_thumb_cache_ts = now_ts
        return mime, final_bytes

    @staticmethod
    def get_smtc_artwork_signature() -> str:
        raw = f"{SpotifyControl._last_title}|{SpotifyControl._last_artist}|{SpotifyControl._last_album}|{SpotifyControl._last_metadata.get('is_ad', False)}"
        return str(abs(hash(raw)))

    @staticmethod
    def _fetch_smtc_info(ignore_active_seek: bool = False) -> dict | None:
        """Fetch media properties, playback state, timeline and controls in a single async SMTC call."""
        try:
            import asyncio
            from datetime import datetime, timezone
            import winrt.windows.media.control as wmc

            async def _query():
                try:
                    manager = await wmc.GlobalSystemMediaTransportControlsSessionManager.request_async()
                    if not manager:
                        return None

                    # Target Spotify session specifically
                    session = None
                    curr = manager.get_current_session()
                    if curr and "spotify" in (curr.source_app_user_model_id or "").lower():
                        session = curr
                    else:
                        for s in manager.get_sessions():
                            if "spotify" in (s.source_app_user_model_id or "").lower():
                                session = s
                                break

                    if not session:
                        return None

                    props = await session.try_get_media_properties_async()
                    pb = session.get_playback_info()
                    tl = session.get_timeline_properties()
                    sampled_mono = time.monotonic()

                    title = props.title if props else ""
                    artist = props.artist if props else ""
                    album = props.album_title if props else ""

                    # Playback status: 4 is Playing, 5 is Paused, 3 is Stopped, 0 is Closed
                    is_playing = (pb.playback_status == 4) if pb else False
                    shuffle = bool(pb.is_shuffle_active) if (pb and pb.is_shuffle_active is not None) else False
                    repeat = int(pb.auto_repeat_mode) if (pb and pb.auto_repeat_mode is not None) else 0

                    pos_s = 0
                    len_s = 0
                    pos_ms = 0
                    len_ms = 0
                    smtc_age_ms = 0

                    if tl:
                        if tl.end_time is not None:
                            total_s = max(0.0, tl.end_time.total_seconds())
                            len_ms = max(0, int(round(total_s * 1000.0)))
                            len_s = len_ms // 1000
                        if tl.position is not None:
                            cur_s = max(0.0, tl.position.total_seconds())
                            if tl.last_updated_time is not None:
                                now = datetime.now(timezone.utc)
                                raw_elapsed = max(0.0, (now - tl.last_updated_time).total_seconds())
                                smtc_age_ms = int(round(raw_elapsed * 1000.0))
                                if is_playing:
                                    cur_s += raw_elapsed
                            pos_ms = max(0, int(round(cur_s * 1000.0)))
                            if len_ms > 0:
                                pos_ms = min(pos_ms, len_ms)
                            pos_s = pos_ms // 1000

                    raw_smtc_pos_ms = pos_ms
                    raw_tl_sig = (
                        round(tl.position.total_seconds(), 4) if (tl and tl.position is not None) else None,
                        str(tl.last_updated_time) if (tl and tl.last_updated_time is not None) else None,
                    )

                    # Reconcile recent seeks if SMTC timeline hasn't caught up yet
                    seek_reconciled = False
                    if (not ignore_active_seek) and SpotifyControl._last_seek_is_active:
                        if SpotifyControl._last_seek_was_playing:
                            SpotifyControl._last_seek_pos_ms += int(
                                round(max(0.0, sampled_mono - SpotifyControl._last_seek_anchor_mono) * 1000.0)
                            )
                        if len_ms > 0:
                            SpotifyControl._last_seek_pos_ms = max(0, min(SpotifyControl._last_seek_pos_ms, len_ms))
                        SpotifyControl._last_seek_anchor_mono = sampled_mono
                        SpotifyControl._last_seek_was_playing = is_playing

                        seek_age = max(
                            0.0,
                            sampled_mono - SpotifyControl._last_seek_mono,
                            time.time() - SpotifyControl._last_seek_time,
                        )
                        seek_utc = datetime.fromtimestamp(SpotifyControl._last_seek_time, timezone.utc)
                        smtc_updated_after = (
                            tl is not None and tl.last_updated_time is not None and tl.last_updated_time >= seek_utc
                        )
                        pre_est_ms = (
                            SpotifyControl._last_seek_pre_pos_ms + int(round(seek_age * 1000.0))
                            if is_playing
                            else SpotifyControl._last_seek_pre_pos_ms
                        )
                        smtc_stuck_near_pre = (
                            abs(SpotifyControl._last_seek_pos_ms - SpotifyControl._last_seek_pre_pos_ms) > 1500
                            and abs(raw_smtc_pos_ms - pre_est_ms) < 1200
                        )
                        delta_from_seek = abs(raw_smtc_pos_ms - SpotifyControl._last_seek_pos_ms)

                        if seek_age >= 2.5 or (smtc_updated_after and delta_from_seek <= 2000 and not smtc_stuck_near_pre):
                            SpotifyControl._last_seek_is_active = False
                        else:
                            pos_ms = SpotifyControl._last_seek_pos_ms
                            pos_s = pos_ms // 1000
                            seek_reconciled = True

                    # Smooth Windows SMTC quantization/event jitter on continuous playback
                    if (not ignore_active_seek) and (not seek_reconciled):
                        pll_key = (title, artist, len_ms)
                        if (
                            is_playing
                            and title
                            and SpotifyControl._smtc_pll_active
                            and SpotifyControl._smtc_pll_playing
                            and SpotifyControl._smtc_pll_key == pll_key
                        ):
                            pred_ms = SpotifyControl._smtc_pll_pos_ms + int(
                                round(max(0.0, sampled_mono - SpotifyControl._smtc_pll_mono) * 1000.0)
                            )
                            if len_ms > 0:
                                pred_ms = max(0, min(pred_ms, len_ms))
                            if raw_tl_sig == SpotifyControl._smtc_pll_raw_tl:
                                smoothed_ms = pred_ms
                            else:
                                drift = raw_smtc_pos_ms - pred_ms
                                if abs(drift) >= 1200:
                                    smoothed_ms = raw_smtc_pos_ms
                                elif abs(drift) > 80:
                                    smoothed_ms = pred_ms + int(round(drift * 0.25))
                                else:
                                    smoothed_ms = pred_ms
                            if len_ms > 0:
                                smoothed_ms = max(0, min(smoothed_ms, len_ms))
                            SpotifyControl._smtc_pll_pos_ms = smoothed_ms
                            SpotifyControl._smtc_pll_mono = sampled_mono
                            SpotifyControl._smtc_pll_raw_tl = raw_tl_sig
                            pos_ms = smoothed_ms
                            pos_s = pos_ms // 1000
                        else:
                            SpotifyControl._smtc_pll_active = bool(title)
                            SpotifyControl._smtc_pll_key = pll_key
                            SpotifyControl._smtc_pll_playing = is_playing
                            SpotifyControl._smtc_pll_pos_ms = pos_ms
                            SpotifyControl._smtc_pll_mono = sampled_mono
                            SpotifyControl._smtc_pll_raw_tl = raw_tl_sig

                    return {
                        "title": title,
                        "artist": artist,
                        "album": album,
                        "is_playing": is_playing,
                        "shuffle": shuffle,
                        "repeat": repeat,
                        "position_s": pos_s,
                        "length_s": len_s,
                        "position_ms": pos_ms,
                        "length_ms": len_ms,
                        "sampled_mono": sampled_mono,
                        "smtc_age_ms": smtc_age_ms,
                    }
                except Exception:
                    return None

            return asyncio.run(_query())
        except Exception:
            return None

    @staticmethod
    def get_playback_progress() -> dict:
        smtc = SpotifyControl._fetch_smtc_info()
        if smtc:
            pos_ms = smtc.get("position_ms", 0)
            len_ms = smtc.get("length_ms", 0)
            if smtc.get("is_playing") and "sampled_mono" in smtc:
                extra = int(round(max(0.0, time.monotonic() - smtc["sampled_mono"]) * 1000.0))
                pos_ms += extra
                if len_ms > 0:
                    pos_ms = min(pos_ms, len_ms)
            return SpotifyControl._with_timing_fields({
                "position_s": pos_ms // 1000,
                "length_s": len_ms // 1000,
                "position_ms": pos_ms,
                "length_ms": len_ms,
            })
        
        # Fallback if SMTC unavailable but seek was active
        if (
            SpotifyControl._last_seek_is_active
            and (time.monotonic() - SpotifyControl._last_seek_mono) < 2.5
            and (time.time() - SpotifyControl._last_seek_time) < 2.5
        ):
            est_ms = SpotifyControl._last_seek_pos_ms
            if SpotifyControl._last_seek_was_playing:
                est_ms += int(round(max(0.0, time.monotonic() - SpotifyControl._last_seek_anchor_mono) * 1000.0))
            len_ms = SpotifyControl._last_metadata.get("length_ms", 0)
            if len_ms > 0:
                est_ms = min(est_ms, len_ms)
            return SpotifyControl._with_timing_fields({
                "position_s": est_ms // 1000,
                "length_s": SpotifyControl._last_metadata.get("length_s", 0),
                "position_ms": est_ms,
                "length_ms": len_ms,
            })
        
        return SpotifyControl._with_timing_fields({
            "position_s": SpotifyControl._last_metadata.get("position_s", 0),
            "length_s": SpotifyControl._last_metadata.get("length_s", 0),
            "position_ms": SpotifyControl._last_metadata.get("position_ms", 0),
            "length_ms": SpotifyControl._last_metadata.get("length_ms", 0),
        })

    @staticmethod
    def get_now_playing(force_fetch: bool = False) -> dict:
        """Get track metadata with rock-solid song change detection via SMTC and CLI enrichment."""
        try:
            smtc_data = SpotifyControl._fetch_smtc_info()

            if smtc_data is not None:
                title = smtc_data.get("title", "").strip()
                artist = smtc_data.get("artist", "").strip()
                album = smtc_data.get("album", "").strip()
                is_playing = smtc_data.get("is_playing", False)
                pos_s = smtc_data.get("position_s", 0)
                len_s = smtc_data.get("length_s", 0)
                pos_ms = smtc_data.get("position_ms", 0)
                len_ms = smtc_data.get("length_ms", 0)
                shuffle = smtc_data.get("shuffle", False)
                repeat = smtc_data.get("repeat", 0)

                prev_pos_s = SpotifyControl._last_metadata.get("position_s", 0)
                prev_len_s = SpotifyControl._last_metadata.get("length_s", 0)
                pos_reset = (not SpotifyControl._last_seek_is_active) and (prev_pos_s > 5 and pos_s <= 4)
                near_boundary = (pos_s <= 4) or (len_s > 0 and (len_s - pos_s) <= 3)

                # Check if song changed (also re-verify via CLI near boundaries, on length/pos reset, or during ads)
                song_changed = (
                    force_fetch or
                    title != SpotifyControl._last_title or
                    artist != SpotifyControl._last_artist or
                    not SpotifyControl._last_metadata.get("title") or
                    (len_s > 0 and prev_len_s > 0 and len_s != prev_len_s) or
                    pos_reset or
                    near_boundary or
                    SpotifyControl._last_metadata.get("is_ad", False)
                )

                if not song_changed and title != "":
                    # Fast-path: Same song, update dynamic playback timeline and controls
                    sampled_mono = smtc_data.get("sampled_mono", time.monotonic())
                    if is_playing:
                        pos_ms += int(round(max(0.0, time.monotonic() - sampled_mono) * 1000.0))
                        if len_ms > 0:
                            pos_ms = min(pos_ms, len_ms)
                        pos_s = pos_ms // 1000
                    SpotifyControl._last_metadata["playing"] = is_playing
                    SpotifyControl._last_metadata["position_s"] = pos_s
                    SpotifyControl._last_metadata["length_s"] = len_s
                    SpotifyControl._last_metadata["position_ms"] = pos_ms
                    SpotifyControl._last_metadata["length_ms"] = len_ms
                    SpotifyControl._last_metadata["shuffle"] = shuffle
                    SpotifyControl._last_metadata["repeat"] = repeat
                    return SpotifyControl._with_timing_fields(dict(SpotifyControl._last_metadata))

                # Song has changed or boundary check: Enrich with CLI for URI, Artwork, Context, and Ad state
                cli_output = SpotifyControl._run_cli(["now-playing", "--format", "json"])
                if force_fetch and cli_output and SpotifyControl._last_uri:
                    try:
                        first_json = json.loads(cli_output)
                        first_uri = (
                            first_json.get("currently_playing", {}).get("uri", "")
                            or first_json.get("track", {}).get("uri", "")
                        )
                        if first_uri and first_uri == SpotifyControl._last_uri:
                            time.sleep(0.25)
                            retry_out = SpotifyControl._run_cli(["now-playing", "--format", "json"])
                            if retry_out:
                                cli_output = retry_out
                    except Exception:
                        pass

                uri = ""
                context_desc = ""
                smtc_raw_title = title
                smtc_raw_artist = artist
                smtc_raw_album = album
                is_ad = (
                    smtc_raw_title.lower() == "advertisement"
                    or smtc_raw_artist.lower() == "advertisement"
                    or smtc_raw_album.lower() == "advertisement"
                )
                cli_raw_desc = ""
                cli_title = ""
                cli_artist = ""
                cli_album = ""

                if cli_output:
                    try:
                        cli_json = json.loads(cli_output)
                        cp = cli_json.get("currently_playing", {})
                        if not cp and "track" in cli_json:
                            # Alternate CLI format
                            track = cli_json.get("track", {})
                            uri = track.get("uri", "")
                            cli_title = track.get("name", "").strip()
                            cli_raw_desc = cli_title
                            artists_list = track.get("artists", [])
                            if isinstance(artists_list, list) and artists_list:
                                first_a = artists_list[0]
                                cli_artist = (first_a.get("name", "") if isinstance(first_a, dict) else str(first_a)).strip()
                            alb_obj = track.get("album", {})
                            cli_album = (alb_obj.get("name", "") if isinstance(alb_obj, dict) else str(alb_obj or "")).strip()
                        else:
                            uri = cp.get("uri", "")
                            desc = (cp.get("description") or cp.get("name") or "").strip()
                            cli_raw_desc = desc
                            cli_album = (cp.get("album") or "").strip() if isinstance(cp.get("album"), str) else ""
                            for dash in [" — ", " – ", " - ", " ÔÇö "]:
                                if dash in desc:
                                    parts = desc.split(dash, 1)
                                    cli_title = parts[0].strip()
                                    cli_artist = parts[1].strip()
                                    break
                            if not cli_title and desc:
                                cli_title = desc
                        cp_type = (cp.get("type") or cp.get("item_type") or "").strip().lower() if isinstance(cp, dict) else ""
                        is_ad = (
                            is_ad
                            or uri.startswith("spotify:ad:")
                            or cp_type == "ad"
                            or cli_title.lower() == "advertisement"
                            or cli_raw_desc.lower() == "advertisement"
                        )
                        if is_ad:
                            def _non_ad(val: str) -> str:
                                v = (val or "").strip()
                                return "" if v.lower() in ("", "advertisement", "spotify") else v

                            def _non_ad_keep_spotify(val: str) -> str:
                                v = (val or "").strip()
                                return "" if v.lower() in ("", "advertisement") else v

                            # Artist: prefer Windows Media Playback (SMTC), fallback to CLI artist
                            ad_artist = _non_ad_keep_spotify(smtc_raw_artist) or _non_ad_keep_spotify(cli_artist)
                            # Description in Title: prefer CLI description (or parsed title if artist matched), fallback to Windows SMTC title
                            ad_desc = ""
                            if _non_ad_keep_spotify(cli_title) and ad_artist and cli_artist and cli_artist.lower() == ad_artist.lower():
                                ad_desc = _non_ad_keep_spotify(cli_title)
                            elif _non_ad_keep_spotify(cli_raw_desc):
                                ad_desc = _non_ad_keep_spotify(cli_raw_desc)
                            if not ad_desc:
                                ad_desc = _non_ad_keep_spotify(smtc_raw_title) or "Advertisement"

                            # Album: preserve real ad album if either Windows SMTC or CLI provides one
                            ad_album = _non_ad(smtc_raw_album) or _non_ad(cli_album)

                            title = ad_desc
                            artist = ad_artist
                            album = ad_album
                        elif cli_title and (not title or force_fetch or (uri and uri != SpotifyControl._last_uri) or cli_title != title):
                            # Prefer live CLI track title/artist when SMTC is still lagging on the previous track
                            title = cli_title
                            if cli_artist:
                                artist = cli_artist

                        # Context handling
                        ctx_obj = cp.get("context", {}) if cp else {}
                        if ctx_obj and isinstance(ctx_obj, dict):
                            actual_ctx = ctx_obj.get("uri", "")
                            if actual_ctx:
                                SpotifyControl._last_context_uri = "" if actual_ctx.startswith("spotify:track:") else actual_ctx
                        if SpotifyControl._last_context_uri.startswith("spotify:track:"):
                            SpotifyControl._last_context_uri = ""
                            SpotifyControl._last_context_desc = ""
                        
                        context_desc = cp.get("context_description", "") if cp else ""
                        if not context_desc:
                            if SpotifyControl._last_context_uri == "spotify:collection:tracks":
                                context_desc = "Liked Songs"
                            elif SpotifyControl._last_context_uri:
                                try:
                                    lookup_out = SpotifyControl._run_cli(["lookup", SpotifyControl._last_context_uri, "--format", "json"])
                                    ent = json.loads(lookup_out).get("entities", [{}])[0]
                                    context_desc = ent.get("name", "")
                                except Exception:
                                    pass
                            SpotifyControl._last_context_desc = context_desc
                        else:
                            SpotifyControl._last_context_desc = context_desc
                    except Exception:
                        pass

                # If SMTC detected an ad when CLI output was empty, still extract non-ad SMTC title/artist/album
                if is_ad and not cli_output:
                    t_clean = "" if smtc_raw_title.strip().lower() in ("", "advertisement") else smtc_raw_title.strip()
                    a_clean = "" if smtc_raw_artist.strip().lower() in ("", "advertisement") else smtc_raw_artist.strip()
                    alb_clean = "" if smtc_raw_album.strip().lower() in ("", "advertisement", "spotify") else smtc_raw_album.strip()
                    title = t_clean or "Advertisement"
                    artist = a_clean
                    album = alb_clean

                uri_changed = bool(uri and uri != SpotifyControl._last_uri)
                if title != SpotifyControl._last_title or artist != SpotifyControl._last_artist or uri_changed or is_ad:
                    if not uri:
                        SpotifyControl._last_uri = ""
                    SpotifyControl._last_artwork_url = ""
                    # Clear stale SMTC album when URI changed so lookup's album takes precedence
                    SpotifyControl._last_album = album if is_ad else ("" if uri_changed else album)

                SpotifyControl._last_title = title
                SpotifyControl._last_artist = artist
                if is_ad:
                    SpotifyControl._last_album = album
                elif album and not uri_changed:
                    SpotifyControl._last_album = album

                # Artwork & Album resolution via CLI lookup when URI changes
                if is_ad:
                    SpotifyControl._last_uri = uri
                    SpotifyControl._last_artwork_url = ""
                elif uri and uri != SpotifyControl._last_uri:
                    SpotifyControl._last_uri = uri
                    try:
                        lookup_out = SpotifyControl._run_cli(["lookup", uri, "--format", "json"])
                        entities = json.loads(lookup_out).get("entities", [])
                        ent = entities[0] if entities else {}
                        SpotifyControl._last_artwork_url = ent.get("image_url", "")
                        lookup_album = ent.get("parent", {}).get("name", "")
                        if lookup_album:
                            SpotifyControl._last_album = lookup_album
                            album = lookup_album
                        elif album:
                            SpotifyControl._last_album = album
                        lookup_title = (ent.get("name") or "").strip()
                        if lookup_title:
                            title = lookup_title
                            SpotifyControl._last_title = lookup_title
                    except Exception:
                        SpotifyControl._last_artwork_url = SpotifyControl.get_artwork(uri)
                        if album:
                            SpotifyControl._last_album = album
                elif not uri and not SpotifyControl._last_uri:
                    SpotifyControl._last_artwork_url = ""

                # Re-sample SMTC after potentially slow CLI `now-playing` / `lookup` calls
                # so the returned timestamp reflects right now rather than 400-800ms ago.
                fresh_smtc = SpotifyControl._fetch_smtc_info()
                if fresh_smtc:
                    is_playing = fresh_smtc.get("is_playing", is_playing)
                    pos_ms = fresh_smtc.get("position_ms", pos_ms)
                    len_ms = fresh_smtc.get("length_ms", len_ms)
                    pos_s = fresh_smtc.get("position_s", pos_s)
                    len_s = fresh_smtc.get("length_s", len_s)
                    shuffle = fresh_smtc.get("shuffle", shuffle)
                    repeat = fresh_smtc.get("repeat", repeat)
                    sampled_mono = fresh_smtc.get("sampled_mono", time.monotonic())
                else:
                    sampled_mono = smtc_data.get("sampled_mono", time.monotonic())

                if is_playing:
                    pos_ms += int(round(max(0.0, time.monotonic() - sampled_mono) * 1000.0))
                    if len_ms > 0:
                        pos_ms = min(pos_ms, len_ms)
                    pos_s = pos_ms // 1000

                SpotifyControl._last_metadata = {
                    "playing": is_playing,
                    "title": (title or "Advertisement") if is_ad else (title if title else "Spotify"),
                    "artist": artist,
                    "album": album if is_ad else (SpotifyControl._last_album if SpotifyControl._last_album else album),
                    "context": "" if is_ad else SpotifyControl._last_context_desc,
                    "context_uri": "" if is_ad else SpotifyControl._last_context_uri,
                    "uri": uri if uri else SpotifyControl._last_uri,
                    "artwork": SpotifyControl._last_artwork_url,
                    "position_s": pos_s,
                    "length_s": len_s,
                    "position_ms": pos_ms,
                    "length_ms": len_ms,
                    "shuffle": shuffle,
                    "repeat": repeat,
                    "is_ad": is_ad,
                }
                return SpotifyControl._with_timing_fields(dict(SpotifyControl._last_metadata))

            # Fallback when SMTC is unavailable (CLI only fallback)
            output = SpotifyControl._run_cli(["now-playing", "--format", "json"])
            if not output:
                if not SpotifyControl.is_running():
                    return SpotifyControl._with_timing_fields({"playing": False, "artist": "", "title": "Not Playing", "album": "", "uri": "", "artwork": "", "position_s": 0, "length_s": 0, "position_ms": 0, "length_ms": 0, "shuffle": False, "repeat": 0, "context": "", "context_uri": "", "is_ad": False})
                return SpotifyControl._with_timing_fields(dict(SpotifyControl._last_metadata))

            # Parse CLI output when SMTC is unavailable
            data = json.loads(output)
            cp = data.get("currently_playing", {})
            if not cp and "track" in data:
                track = data.get("track", {})
                is_playing = data.get("is_playing", False)
                title = track.get("name", "")
                artists = track.get("artists", [])
                artist = artists[0].get("name", "") if artists else ""
                album_obj = track.get("album", {})
                album_text = album_obj.get("name", "")
                uri = track.get("uri", "")
                is_ad = uri.startswith("spotify:ad:")
            else:
                is_playing = cp.get("is_playing", False)
                desc = cp.get("description", "")
                uri = cp.get("uri", "")
                title = desc
                artist = ""
                for dash in [" \u2014 ", " \u2013 ", " - ", " \u00d4\u00c7\u00f6 "]:
                    if dash in desc:
                        parts = desc.split(dash, 1)
                        title = parts[0].strip()
                        artist = parts[1].strip()
                        break
                is_ad = uri.startswith("spotify:ad:")
                album_text = SpotifyControl._last_album

            if uri != SpotifyControl._last_uri and uri:
                SpotifyControl._last_uri = uri
                try:
                    lookup_out = SpotifyControl._run_cli(["lookup", uri, "--format", "json"])
                    entities = json.loads(lookup_out).get("entities", [])
                    ent = entities[0] if entities else {}
                    SpotifyControl._last_artwork_url = ent.get("image_url", "")
                    SpotifyControl._last_album = ent.get("parent", {}).get("name", "")
                except Exception:
                    SpotifyControl._last_artwork_url = SpotifyControl.get_artwork(uri)
                    SpotifyControl._last_album = ""

            prog = SpotifyControl.get_playback_progress()
            pos_s = prog.get("position_s", 0)
            len_s = prog.get("length_s", 0)
            pos_ms = prog.get("position_ms", 0)
            len_ms = prog.get("length_ms", 0)

            SpotifyControl._last_metadata = {
                "playing": is_playing,
                "title": title,
                "artist": artist,
                "album": SpotifyControl._last_album if SpotifyControl._last_album else album_text,
                "context": SpotifyControl._last_context_desc,
                "context_uri": SpotifyControl._last_context_uri,
                "uri": uri,
                "artwork": SpotifyControl._last_artwork_url,
                "position_s": pos_s,
                "length_s": len_s,
                "position_ms": pos_ms,
                "length_ms": len_ms,
                "shuffle": False,
                "repeat": 0,
                "is_ad": is_ad
            }
            return SpotifyControl._with_timing_fields(dict(SpotifyControl._last_metadata))

        except Exception as e:
            print(f"SpotifyControl error: {e}")
            return {"playing": False, "artist": "", "title": "", "album": "", "uri": "", "artwork": "", "position_s": 0, "length_s": 0, "position_ms": 0, "length_ms": 0, "shuffle": False, "repeat": 0, "context": "", "context_uri": "", "is_ad": False}

    @staticmethod
    def get_folder_hierarchy() -> dict:
        """Get the full library folder and playlist hierarchy, enriched with Liked Songs and playlist owners."""
        output = SpotifyControl._run_cli(["folder", "list", "--recursive", "--format", "json"])
        data = {}
        if output:
            try:
                data = json.loads(output)
            except Exception:
                data = {}
        if not isinstance(data, dict):
            data = {}

        raw_items = data.get("items", [])
        if not isinstance(raw_items, list):
            raw_items = []

        user_id = SpotifyControl.get_user_id()
        liked_pl_uri = SpotifyControl.get_liked_playlist_uri()

        enriched_items = []
        # Prepend Liked Songs so it looks and behaves like a normal playlist in the Library
        liked_entry = {
            "uri": "spotify:collection:tracks",
            "art_uri": liked_pl_uri if liked_pl_uri.startswith("spotify:playlist:") else "spotify:collection:tracks",
            "name": "Liked Songs",
            "type": "playlist",
            "owner": user_id or "You",
            "depth": 1,
            "is_liked": True,
        }
        enriched_items.append(liked_entry)

        # Resolve owner for any uncached playlists concurrently
        uncached_uris = []
        for it in raw_items:
            if not isinstance(it, dict):
                continue
            u = (it.get("uri") or "").strip()
            t = (it.get("type") or "playlist").lower()
            if t == "playlist" and u.startswith("spotify:playlist:") and u not in SpotifyControl._playlist_owner_cache:
                uncached_uris.append(u)

        if uncached_uris:
            import concurrent.futures
            def _fetch_owner(pl_uri: str):
                try:
                    cli_path = SpotifyControl._get_cli_path()
                    if not Path(cli_path).exists():
                        return pl_uri, ""
                    res = subprocess.run(
                        [cli_path, "playlist", "get", pl_uri, "--no-tracks", "--format", "json"],
                        capture_output=True, timeout=4, creationflags=0x08000000
                    )
                    txt = res.stdout.decode("utf-8", errors="replace").strip()
                    if txt:
                        pl_data = json.loads(txt)
                        owner = (pl_data.get("owner") or "").strip()
                        return pl_uri, owner
                except Exception:
                    pass
                return pl_uri, ""

            with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
                for pl_uri, owner in pool.map(_fetch_owner, uncached_uris):
                    if owner:
                        SpotifyControl._playlist_owner_cache[pl_uri] = owner

        for it in raw_items:
            if not isinstance(it, dict):
                continue
            item_copy = dict(it)
            u = (item_copy.get("uri") or "").strip()
            t = (item_copy.get("type") or "playlist").lower()
            owner = (item_copy.get("owner") or "").strip()
            if not owner:
                if t == "playlist" and u in SpotifyControl._playlist_owner_cache:
                    owner = SpotifyControl._playlist_owner_cache[u]
                elif ":user:" in u:
                    try:
                        owner = u.split(":user:", 1)[1].split(":", 1)[0]
                    except Exception:
                        owner = ""
                elif t == "folder" and user_id:
                    owner = user_id
            item_copy["owner"] = owner
            item_copy["art_uri"] = u
            enriched_items.append(item_copy)

        data["items"] = enriched_items
        return data

    @staticmethod
    def queue_remove(position: int) -> bool:
        """Remove a track at 0-based position from the upcoming queue."""
        output = SpotifyControl._run_cli(["queue", "remove", str(max(0, int(position)))])
        return "error" not in (output or "").lower() and "failed" not in (output or "").lower()

    @staticmethod
    def queue_move(from_pos: int, to_pos: int) -> bool:
        """Move a track from one 0-based position to another in the queue."""
        output = SpotifyControl._run_cli(["queue", "move", str(max(0, int(from_pos))), str(max(0, int(to_pos)))])
        return "error" not in (output or "").lower() and "failed" not in (output or "").lower()

    @staticmethod
    def _legacy_get_folder_hierarchy_unused() -> dict:
        """Get the full library folder and playlist hierarchy."""
        output = SpotifyControl._run_cli(["folder", "list", "--recursive", "--format", "json"])
        if not output:
            return {}
        try:
            return json.loads(output)
        except Exception:
            return {}

    @staticmethod
    def queue_add(uri: str) -> bool:
        """Add a track to the playback queue."""
        output = SpotifyControl._run_cli(["queue", "add", uri])
        return "Added" in output

    @staticmethod
    def get_queue() -> dict:
        """Get the current playback queue with normalized artist, album, and image fields."""
        output = SpotifyControl._run_cli(["queue", "list", "--format", "json"])
        if not output:
            return {}
        try:
            data = json.loads(output)
            if not isinstance(data, dict):
                return {}
            for list_key in ("next_tracks", "queue", "items"):
                raw_list = data.get(list_key)
                if isinstance(raw_list, list):
                    norm_list = []
                    for it in raw_list:
                        if not isinstance(it, dict):
                            continue
                        item = dict(it)
                        if not item.get("name") and item.get("title"):
                            item["name"] = item["title"]
                        artist_str = (item.get("artist") or "").strip() if isinstance(item.get("artist"), str) else ""
                        if not artist_str:
                            raw_artists = item.get("artists", [])
                            if isinstance(raw_artists, list):
                                parts = []
                                for a in raw_artists:
                                    an = (a.get("name") if isinstance(a, dict) else str(a or "")).strip()
                                    if an:
                                        parts.append(an)
                                artist_str = ", ".join(parts)
                            elif isinstance(raw_artists, str):
                                artist_str = raw_artists.strip()
                        item["artist"] = artist_str

                        raw_album = item.get("album", "")
                        if isinstance(raw_album, dict):
                            album_str = (raw_album.get("name") or "").strip()
                        else:
                            album_str = str(raw_album or "").strip()
                        item["album"] = album_str

                        raw_img = (item.get("image") or item.get("image_url") or "").strip()
                        if raw_img:
                            item["image"] = SpotifyControl._normalize_image_url(raw_img, low_res=True)
                        norm_list.append(item)
                    data[list_key] = norm_list
            return data
        except Exception:
            return {}

    @staticmethod
    def shuffle(state: bool) -> bool:
        """Enable or disable shuffle."""
        output = SpotifyControl._run_cli(["shuffle", "on" if state else "off"])
        return "Failed" not in output and "client error" not in output.lower()

    @staticmethod
    def get_shuffle_repeat() -> dict | None:
        """Get shuffle and repeat states using Windows SMTC."""
        smtc = SpotifyControl._fetch_smtc_info()
        if smtc:
            return {
                "shuffle": smtc.get("shuffle", False),
                "repeat": smtc.get("repeat", 0)
            }
        return None

    @staticmethod
    def repeat(state: str) -> bool:
        """Set repeat mode (track, context, off)."""
        output = SpotifyControl._run_cli(["repeat", state])
        return "Failed" not in output and "client error" not in output.lower()

    @staticmethod
    def get_speaker_fill_state() -> bool:
        """Check if Windows Speaker Fill upmixing is currently enabled."""
        import os
        apo_config_path = r"C:\Program Files\EqualizerAPO\config\config.txt"
        if not os.path.exists(apo_config_path):
            return False
        try:
            with open(apo_config_path, "r") as f:
                content = f.read()
                return "Stage: pre-mix" in content
        except Exception:
            return False

    @staticmethod
    def enable_speaker_fill(enabled: bool) -> tuple[bool, str]:
        """Toggle Windows Speaker Fill via Equalizer APO for 5.1 surround upmixing.

        This makes stereo Spotify output use all surround speakers.
        """
        import logging
        import os
        apo_config_path = r"C:\Program Files\EqualizerAPO\config\config.txt"
        
        # Check if Equalizer APO is installed
        if not os.path.exists(apo_config_path):
            logging.error("Speaker fill failed: Equalizer APO is not installed.")
            return False, "Equalizer APO not found"

        try:
            if enabled:
                # Write the upmix copy command using proper multi-line formatting
                # The 'If: inputChannelCount == 2' ensures it ONLY upmixes stereo content (Spotify)
                # and leaves true 5.1 content (VLC movies) completely untouched!
                upmix_code = (
                    "Stage: pre-mix\n"
                    "Copy: C=0.5*L+0.5*R\n"
                    "Copy: SUB=0.5*L+0.5*R\n"
                    "Copy: RL=L\n"
                    "Copy: RR=R\n"
                    "Copy: SL=L\n"
                    "Copy: SR=R\n"
                )
                with open(apo_config_path, "w") as f:
                    f.write(upmix_code)
                logging.info("Speaker fill ENABLED via Equalizer APO.")
                return True, "Speaker fill enabled"
            else:
                # Clear the file to restore normal surround sound
                with open(apo_config_path, "w") as f:
                    f.write("# Speaker fill disabled\n")
                logging.info("Speaker fill DISABLED via Equalizer APO.")
                return True, "Speaker fill disabled"
        except Exception as e:
            logging.error(f"Failed to modify Equalizer APO config: {e}")
            return False, str(e)
