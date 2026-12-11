"""
Local Music Management & PyMusicIndexer Bridge for Media Centre
==============================================================
Integrates PyMusicIndexer's Smart Incremental HDD Engine,
metadata extraction, cover art discovery, fingerprinting, and
audio playback into the Media Center remote server and tablet app.
"""

from __future__ import annotations

import os
import sys
import json
import time
import base64
import struct
import logging
import threading
import subprocess
import string
import urllib.request
from collections import OrderedDict
from pathlib import Path
from typing import List, Dict, Any, Optional, Tuple

logger = logging.getLogger("local_music")

# Ensure PyMusicIndexer is on sys.path
_INDEXER_DIR = Path(__file__).resolve().parent.parent / "PyMusicIndexer"
if str(_INDEXER_DIR) not in sys.path:
    sys.path.insert(0, str(_INDEXER_DIR))

try:
    from media_scanner.storage import StorageManager, DEFAULT_SONGS_JSON, DEFAULT_UNINDEXED_JSON
    from media_scanner.scanner import AudioIndexer, ScanResult
    from media_scanner.metadata import AudioMetadata, VLCMetadataEnricher, format_seconds
    from media_scanner.player import BaseAudioPlayer, get_best_player
    from media_scanner.artwork import AlbumArtManager
    from media_scanner.writer import AudioMetadataWriter
    INDEXER_AVAILABLE = True
except Exception as e:
    logger.warning(f"PyMusicIndexer import error: {e}")
    INDEXER_AVAILABLE = False


class LocalMusicManager:
    """Singleton manager for local indexed music catalog and playback."""

    _instance: Optional[LocalMusicManager] = None
    _lock = threading.Lock()

    def __init__(self):
        self.indexer_dir = _INDEXER_DIR
        self.songs_json_path = self.indexer_dir / "indexed_songs.json"
        self.unindexed_json_path = self.indexer_dir / "unindexed_files.json"

        self._player: Optional[BaseAudioPlayer] = None
        self._current_track: Optional[Dict[str, Any]] = None
        self._queue: List[Dict[str, Any]] = []
        self._queue_lock = threading.Lock()
        self._is_paused = False
        self._track_started_playing = False
        self._play_start_ts = 0.0
        self._playback_monitor_started = False
        self._art_cache: OrderedDict[str, Tuple[str, bytes]] = OrderedDict()
        self._art_cache_lock = threading.Lock()
        self._songs_cache_key: Optional[Tuple[int, int]] = None
        self._songs_cache: List[Dict[str, Any]] = []
        self._songs_cache_lock = threading.Lock()
        self._is_scanning = False
        self._scan_progress: Dict[str, Any] = {
            "status": "idle",
            "progress_percent": 0,
            "current_file": "",
            "current_file_index": 0,
            "total_files": 0,
            "songs_indexed": 0,
            "total_songs": 0,
            "last_scan_time": 0,
        }

        self._is_fingerprinting = False
        self._fingerprint_progress: Dict[str, Any] = {
            "status": "idle",
            "progress_percent": 0,
            "current_file": "",
            "current_file_index": 0,
            "total_files": 0,
            "enriched_count": 0,
        }

        self._gui_process: Optional[subprocess.Popen] = None

    @classmethod
    def get_instance(cls) -> LocalMusicManager:
        with cls._lock:
            if cls._instance is None:
                cls._instance = LocalMusicManager()
            return cls._instance

    # ── Folder Configuration & Directory Browsing ─────────────────────────────

    def get_configured_folders(self) -> List[str]:
        """Return explicitly saved music directories from config.json."""
        config_path = Path(__file__).resolve().parent.parent / "config.json"
        if config_path.exists():
            try:
                cfg = json.loads(config_path.read_text(encoding="utf-8"))
                folders = cfg.get("music_folders") or cfg.get("local_music_folders")
                if isinstance(folders, list):
                    return [os.path.normpath(f) for f in folders if isinstance(f, str) and os.path.isdir(f)]
            except Exception:
                pass
        return []

    def set_configured_folders(self, folders: List[str]) -> bool:
        """Persist user selected music folders to config.json."""
        config_path = Path(__file__).resolve().parent.parent / "config.json"
        cfg = {}
        if config_path.exists():
            try:
                cfg = json.loads(config_path.read_text(encoding="utf-8"))
            except Exception:
                cfg = {}
        clean_folders = []
        for f in folders:
            if f and isinstance(f, str):
                norm = os.path.normpath(f)
                if norm not in clean_folders:
                    clean_folders.append(norm)
        cfg["music_folders"] = clean_folders
        try:
            config_path.write_text(json.dumps(cfg, indent=2), encoding="utf-8")
            return True
        except Exception as e:
            logger.error(f"Failed to save music folders: {e}")
            return False

    def add_configured_folder(self, folder: str) -> List[str]:
        current = self.get_configured_folders()
        norm = os.path.normpath(folder)
        if norm not in current:
            current.append(norm)
            self.set_configured_folders(current)
        return current

    def remove_configured_folder(self, folder: str) -> List[str]:
        current = self.get_configured_folders()
        norm = os.path.normpath(folder)
        updated = [f for f in current if f != norm]
        self.set_configured_folders(updated)
        return updated

    def get_default_music_folders(self) -> List[str]:
        """Return configured folders or system auto-detected default paths."""
        configured = self.get_configured_folders()
        if configured:
            return configured

        folders = []
        user_music = Path.home() / "Music"
        if user_music.exists():
            folders.append(str(user_music))

        onedrive_music = Path.home() / "OneDrive" / "Music"
        if onedrive_music.exists():
            folders.append(str(onedrive_music))

        project_media = Path(__file__).resolve().parent.parent / "media"
        if project_media.exists() and str(project_media) not in folders:
            folders.append(str(project_media))

        return folders

    def browse_path(self, path: Optional[str] = None) -> Dict[str, Any]:
        """Enumerate root drives or subdirectories on PC for the tablet folder chooser."""
        if not path or path.strip() == "":
            drives = []
            for letter in string.ascii_uppercase:
                drive_str = f"{letter}:\\"
                if os.path.exists(drive_str):
                    drives.append(drive_str)
            return {
                "current_path": "",
                "parent_path": None,
                "folders": drives,
                "is_drives": True
            }

        abs_path = os.path.abspath(path)
        if not os.path.isdir(abs_path):
            return {
                "current_path": abs_path,
                "parent_path": "",
                "folders": [],
                "error": "Directory does not exist",
                "is_drives": False
            }

        subfolders = []
        try:
            with os.scandir(abs_path) as it:
                for entry in it:
                    try:
                        if entry.is_dir(follow_symlinks=False):
                            name = entry.name
                            if not name.startswith("$") and not name.startswith("."):
                                subfolders.append(name)
                    except Exception:
                        continue
        except Exception as e:
            logger.error(f"Error reading directory {abs_path}: {e}")

        subfolders.sort(key=str.lower)
        parent = os.path.dirname(abs_path)
        if parent == abs_path or not parent:
            parent = ""  # Return to drive list
        return {
            "current_path": abs_path,
            "parent_path": parent,
            "folders": subfolders,
            "is_drives": False
        }

    # ── Songs Catalog & Queries ───────────────────────────────────────────────

    def get_songs(self) -> List[Dict[str, Any]]:
        """Return all indexed songs as serializable dictionaries (cached in memory by file mtime/size)."""
        if not self.songs_json_path.exists():
            return []

        try:
            st = os.stat(self.songs_json_path)
            cache_key = (st.st_mtime_ns, st.st_size)
            with self._songs_cache_lock:
                if self._songs_cache_key == cache_key:
                    return self._songs_cache
            with open(self.songs_json_path, "r", encoding="utf-8") as f:
                data = json.load(f)
                if isinstance(data, list):
                    songs_list = data
                elif isinstance(data, dict) and "songs" in data:
                    songs_list = data.get("songs", [])
                else:
                    songs_list = []
            with self._songs_cache_lock:
                self._songs_cache_key = cache_key
                self._songs_cache = songs_list
            with self._art_cache_lock:
                self._art_cache.clear()
            return songs_list
        except Exception as e:
            logger.error(f"Error loading indexed songs: {e}")

        return []

    def _song_has_art(self, s: Dict[str, Any], dir_art_cache: Optional[Dict[str, bool]] = None) -> bool:
        if s.get("has_album_art") or s.get("album_art_web_url"):
            return True
        art_path = s.get("album_art_path") or ""
        if art_path:
            if art_path.startswith("file:///"):
                art_path = art_path[8:].replace("/", os.sep)
            if os.path.isfile(art_path):
                return True
        artist = (s.get("contributing_artists") or s.get("artist") or "").strip()
        album = (s.get("album") or "").strip()
        if INDEXER_AVAILABLE and artist and not artist.lower().startswith("unknown"):
            try:
                if AlbumArtManager.get_cached_image_url(artist, album):
                    return True
                if album and not album.lower().startswith("unknown"):
                    if AlbumArtManager.find_vlc_cached_art(artist, album):
                        return True
            except Exception:
                pass
        file_path = s.get("file_path") or ""
        if file_path and INDEXER_AVAILABLE:
            folder = os.path.dirname(os.path.abspath(file_path))
            if dir_art_cache is not None and folder in dir_art_cache:
                return dir_art_cache[folder]
            found = False
            try:
                found = bool(AlbumArtManager.find_local_artwork(file_path))
            except Exception:
                found = False
            if dir_art_cache is not None:
                dir_art_cache[folder] = found
            return found
        return False

    def get_artists(self) -> List[Dict[str, Any]]:
        """Return grouped list of artists with track counts."""
        songs = self.get_songs()
        dir_art_cache: Dict[str, bool] = {}
        artist_map: Dict[str, Dict[str, Any]] = {}
        for s in songs:
            art = (s.get("contributing_artists") or s.get("artist") or "Unknown Artist").strip()
            if not art:
                art = "Unknown Artist"
            if art not in artist_map:
                artist_map[art] = {
                    "artist": art,
                    "song_count": 0,
                    "albums": set(),
                    "art_url": s.get("album_art_web_url") or "",
                    "has_art": False,
                    "sample_path": s.get("file_path") or "",
                }
            artist_map[art]["song_count"] += 1
            if s.get("album"):
                artist_map[art]["albums"].add(s.get("album"))
            if not artist_map[art]["art_url"] and s.get("album_art_web_url"):
                artist_map[art]["art_url"] = s.get("album_art_web_url")
            if not artist_map[art]["has_art"] and self._song_has_art(s, dir_art_cache):
                artist_map[art]["has_art"] = True
                if s.get("file_path"):
                    artist_map[art]["sample_path"] = s.get("file_path")

        result = []
        for art, data in sorted(artist_map.items(), key=lambda x: x[0].lower()):
            result.append({
                "artist": data["artist"],
                "song_count": data["song_count"],
                "album_count": len(data["albums"]),
                "art_url": data["art_url"],
                "has_art": data["has_art"],
                "sample_path": data["sample_path"],
            })
        return result

    def get_albums(self) -> List[Dict[str, Any]]:
        """Return grouped list of albums with artist and cover art."""
        songs = self.get_songs()
        dir_art_cache: Dict[str, bool] = {}
        album_map: Dict[str, Dict[str, Any]] = {}
        for s in songs:
            alb = (s.get("album") or "Unknown Album").strip()
            art = (s.get("contributing_artists") or s.get("artist") or "Unknown Artist").strip()
            key = f"{alb}___{art}".lower()
            if key not in album_map:
                album_map[key] = {
                    "album": alb,
                    "artist": art,
                    "track_count": 0,
                    "year": s.get("year") or "",
                    "art_url": s.get("album_art_web_url") or "",
                    "has_art": False,
                    "sample_path": s.get("file_path") or "",
                }
            album_map[key]["track_count"] += 1
            if not album_map[key]["art_url"] and s.get("album_art_web_url"):
                album_map[key]["art_url"] = s.get("album_art_web_url")
            if not album_map[key]["has_art"] and self._song_has_art(s, dir_art_cache):
                album_map[key]["has_art"] = True
                if s.get("file_path"):
                    album_map[key]["sample_path"] = s.get("file_path")

        result = []
        for _, data in sorted(album_map.items(), key=lambda x: x[1]["album"].lower()):
            result.append(data)
        return result

    def get_incomplete_songs(self) -> List[Dict[str, Any]]:
        """Return songs with incomplete metadata or missing artwork."""
        review = self.get_fingerprint_review()
        return review.get("failed", [])

    def get_fingerprint_review(self) -> Dict[str, Any]:
        """Return categorized review data split into worked vs didn't work, plus detailed numbers."""
        all_songs = self.get_songs()
        worked_list = []
        failed_list = []
        missing_art_count = 0
        missing_tags_count = 0

        for s in all_songs:
            title = (s.get("title") or "").strip()
            artist = (s.get("artist") or s.get("contributing_artists") or "").strip()
            album = (s.get("album") or "").strip()
            has_art = bool(s.get("has_album_art") or s.get("album_art_web_url") or s.get("album_art_path"))
            
            missing_fields = []
            stem = os.path.splitext(s.get("file_name", ""))[0].lower()
            if not title or title.lower() in ("unknown", "untitled", stem):
                missing_fields.append("Title")
            if not artist or artist.lower() in ("unknown", "unknown artist", "various"):
                missing_fields.append("Artist")
            if not album or album.lower() in ("unknown", "unknown album"):
                missing_fields.append("Album")
            if not has_art:
                missing_fields.append("Artwork")

            if not has_art:
                missing_art_count += 1
            if any(f in ("Title", "Artist", "Album") for f in missing_fields):
                missing_tags_count += 1

            vlc_status = (s.get("vlc_status") or "").strip()
            vlc_fp = bool(s.get("vlc_fingerprinted", False))
            
            # Worked if VLC enriched it, or art/tags were resolved and complete
            is_worked = (vlc_status == "VLC Enriched") or (vlc_fp and len(missing_fields) == 0) or bool(s.get("tags_saved", False))

            entry = {
                "file_path": s.get("file_path", ""),
                "file_name": s.get("file_name", ""),
                "title": title or s.get("file_name", "Untitled"),
                "artist": artist or "Unknown Artist",
                "album": album or "",
                "status": vlc_status if vlc_status else ("Complete" if len(missing_fields) == 0 else "Needs Fingerprinting"),
                "worked": is_worked,
                "missing_fields_list": missing_fields,
            }

            if is_worked:
                worked_list.append(entry)
            elif len(missing_fields) > 0 or vlc_fp:
                failed_list.append(entry)

        unindexed = self.get_unindexed_files()

        return {
            "total_songs": len(all_songs),
            "total_needing_fp": len(failed_list),
            "total_worked": len(worked_list),
            "total_failed": len(failed_list),
            "total_missing_art": missing_art_count,
            "total_missing_tags": missing_tags_count,
            "total_unindexed": len(unindexed),
            "worked": worked_list[:150],
            "failed": failed_list[:150],
            "incomplete": failed_list[:150],
        }

    def get_unindexed_files(self) -> List[Dict[str, Any]]:
        """Return non-audio or failed/corrupt files from unindexed_files.json."""
        if not self.unindexed_json_path.exists():
            return []
        try:
            with open(self.unindexed_json_path, "r", encoding="utf-8") as f:
                data = json.load(f)
                if isinstance(data, list):
                    return data
                elif isinstance(data, dict) and "files" in data:
                    return data.get("files", [])
        except Exception as e:
            logger.error(f"Error loading unindexed files: {e}")
        return []

    def get_indexing_ui_state(self) -> Dict[str, Any]:
        """Instantaneous in-memory snapshot for high-speed UI updates (0 disk I/O)."""
        return {
            "is_scanning": self._is_scanning,
            "scan_progress": dict(self._scan_progress),
            "is_fingerprinting": self._is_fingerprinting,
            "fingerprint_progress": dict(self._fingerprint_progress),
        }

    def get_catalog_stats(self) -> Dict[str, Any]:
        """Return library summary statistics and status."""
        if self._is_scanning:
            live_indexed = self._scan_progress.get("songs_indexed", 0)
            return {
                "total_songs": live_indexed,
                "total_needing_fp": 0,
                "total_worked": 0,
                "total_failed": 0,
                "total_missing_art": 0,
                "unindexed_count": 0,
                "incomplete_count": 0,
                "configured_folders": self.get_configured_folders(),
                "has_configured_folders": len(self.get_configured_folders()) > 0,
                "is_scanning": True,
                "scan_progress": dict(self._scan_progress),
                "is_fingerprinting": self._is_fingerprinting,
                "fingerprint_progress": dict(self._fingerprint_progress),
                "player_status": self.get_player_status(),
            }

        review = self.get_fingerprint_review()
        configured_folders = self.get_configured_folders()

        return {
            "total_songs": review.get("total_songs", 0),
            "total_needing_fp": review.get("total_needing_fp", 0),
            "total_worked": review.get("total_worked", 0),
            "total_failed": review.get("total_failed", 0),
            "total_missing_art": review.get("total_missing_art", 0),
            "unindexed_count": review.get("total_unindexed", 0),
            "incomplete_count": review.get("total_needing_fp", 0),
            "configured_folders": configured_folders,
            "has_configured_folders": len(configured_folders) > 0,
            "is_scanning": self._is_scanning,
            "scan_progress": dict(self._scan_progress),
            "is_fingerprinting": self._is_fingerprinting,
            "fingerprint_progress": dict(self._fingerprint_progress),
            "player_status": self.get_player_status(),
        }

    # ── Scanning ──────────────────────────────────────────────────────────────

    def start_scan_async(self, folders: Optional[List[str]] = None, force_full: bool = False) -> bool:
        """Trigger an incremental background scan without blocking."""
        if self._is_scanning:
            return False

        target_folders = folders or self.get_default_music_folders()
        if not target_folders:
            logger.warning("No music folders found to scan.")
            return False

        thread = threading.Thread(
            target=self._run_scan_worker,
            args=(target_folders, force_full),
            daemon=True,
            name="MusicIndexerScanThread"
        )
        thread.start()
        return True

    def _run_scan_worker(self, folders: List[str], force_full: bool):
        self._is_scanning = True
        self._scan_progress = {
            "status": "scanning",
            "progress_percent": 0,
            "current_file": "",
            "current_file_index": 0,
            "total_files": 0,
            "songs_indexed": 0,
            "total_songs": 0,
            "last_scan_time": 0,
        }

        try:
            cached_songs = {}
            cached_unindexed = {}
            if not force_full:
                try:
                    cached_songs, cached_unindexed, _ = StorageManager.load_cached_library(
                        songs_filepath=str(self.songs_json_path),
                        unindexed_filepath=str(self.unindexed_json_path),
                    )
                except Exception as ex:
                    logger.warning(f"Could not load cache: {ex}")

            # Count valid cached songs that belong to target folders
            valid_cached_count = 0
            if cached_songs and not force_full:
                for s_path in cached_songs.keys():
                    if os.path.exists(s_path):
                        for f in folders:
                            try:
                                if os.path.commonpath([os.path.abspath(s_path), os.path.abspath(f)]) == os.path.abspath(f):
                                    valid_cached_count += 1
                                    break
                            except Exception:
                                pass

            indexed_count = valid_cached_count
            self._scan_progress["songs_indexed"] = indexed_count
            self._scan_progress["total_songs"] = indexed_count

            indexer = AudioIndexer(enable_vlc_enrichment=True)

            def on_song(meta):
                nonlocal indexed_count
                indexed_count += 1
                self._scan_progress["songs_indexed"] = indexed_count
                self._scan_progress["total_songs"] = indexed_count

            def on_progress(current: int, total: int, file_path: str):
                pct = int((current / max(1, total)) * 100)
                fname = os.path.basename(file_path)
                self._scan_progress["progress_percent"] = pct
                self._scan_progress["current_file"] = fname
                self._scan_progress["current_file_index"] = current
                self._scan_progress["total_files"] = total
                self._scan_progress["songs_indexed"] = indexed_count
                self._scan_progress["total_songs"] = indexed_count
                # Live terminal update
                print(f"\r[Media Centre Indexer] [{current}/{total}] ({pct}%) Indexing: {fname[:40]:<40}", end="", flush=True)

            result = indexer.scan_folders(
                folder_paths=folders,
                recursive=True,
                cached_songs=cached_songs if not force_full else {},
                cached_unindexed=cached_unindexed if not force_full else {},
                progress_callback=on_progress,
                on_song_indexed=on_song,
            )

            StorageManager.save_scan_result(
                result,
                songs_filepath=str(self.songs_json_path),
                unindexed_filepath=str(self.unindexed_json_path),
            )

            self._scan_progress["status"] = "completed"
            self._scan_progress["songs_indexed"] = len(result.songs)
            self._scan_progress["total_songs"] = len(result.songs)
            self._scan_progress["last_scan_time"] = result.elapsed_time_seconds
            print(f"\n[Media Centre Indexer] Scan complete: {len(result.songs)} songs indexed in {result.elapsed_time_seconds:.2f}s")
            logger.info(f"Scan complete: {len(result.songs)} songs indexed in {result.elapsed_time_seconds:.2f}s")
        except Exception as e:
            logger.error(f"Scan worker failed: {e}")
            self._scan_progress["status"] = f"error: {e}"
        finally:
            self._is_scanning = False

    # ── Fingerprinting & Metadata Enrichment ──────────────────────────────────

    def start_fingerprint_async(self) -> bool:
        """Run LibVLC fingerprinting on incomplete songs in the background."""
        if self._is_scanning or self._is_fingerprinting:
            return False
        thread = threading.Thread(
            target=self._run_fingerprint_worker,
            daemon=True,
            name="VLCFingerprintThread"
        )
        thread.start()
        return True

    def _run_fingerprint_worker(self):
        self._is_fingerprinting = True
        self._fingerprint_progress = {
            "status": "fingerprinting",
            "progress_percent": 0,
            "current_file": "",
            "current_file_index": 0,
            "total_files": 0,
            "enriched_count": 0,
        }
        try:
            cached_songs, _, _ = StorageManager.load_cached_library(
                songs_filepath=str(self.songs_json_path),
                unindexed_filepath=str(self.unindexed_json_path),
            )
            all_list = list(cached_songs.values())
            incomplete_list = [s for s in all_list if s.has_incomplete_metadata or not s.has_album_art]
            total = len(incomplete_list)
            enriched = 0
            self._fingerprint_progress["total_files"] = total

            for idx, song in enumerate(incomplete_list, start=1):
                fname = song.file_name
                self._fingerprint_progress["current_file"] = fname
                self._fingerprint_progress["current_file_index"] = idx
                self._fingerprint_progress["progress_percent"] = int((idx / max(1, total)) * 100)
                try:
                    changed = VLCMetadataEnricher.enrich(song)
                    if changed:
                        enriched += 1
                        self._fingerprint_progress["enriched_count"] = enriched
                except Exception:
                    pass
                print(f"\r[Media Centre Fingerprinter] [{idx}/{total}] Fingerprinting: {fname[:40]:<40}", end="", flush=True)

            StorageManager.update_songs_catalog(all_list, str(self.songs_json_path))
            self._fingerprint_progress["status"] = "completed"
            self._fingerprint_progress["progress_percent"] = 100
            print(f"\n[Media Centre Fingerprinter] Complete: {enriched} songs enriched.")
        except Exception as e:
            logger.error(f"Fingerprinting failed: {e}")
            self._fingerprint_progress["status"] = f"error: {e}"
        finally:
            self._is_fingerprinting = False

    def start_fetch_art_async(self) -> bool:
        """Search and download album artwork for tracks missing covers."""
        if self._is_scanning or self._is_fingerprinting:
            return False
        thread = threading.Thread(
            target=self._run_fetch_art_worker,
            daemon=True,
            name="FetchArtThread"
        )
        thread.start()
        return True

    def _run_fetch_art_worker(self):
        self._is_fingerprinting = True
        self._fingerprint_progress = {
            "status": "fetching_art",
            "progress_percent": 0,
            "current_file": "",
            "enriched_count": 0,
        }
        try:
            cached_songs, _, _ = StorageManager.load_cached_library(
                songs_filepath=str(self.songs_json_path),
                unindexed_filepath=str(self.unindexed_json_path),
            )
            all_list = list(cached_songs.values())
            missing_art = [s for s in all_list if not s.has_album_art]
            total = len(missing_art)
            fetched = 0

            for idx, song in enumerate(missing_art, start=1):
                self._fingerprint_progress["current_file"] = song.file_name
                self._fingerprint_progress["progress_percent"] = int((idx / max(1, total)) * 100)
                try:
                    art_mgr = AlbumArtManager()
                    resolved = art_mgr.resolve_artwork(song, enable_online_download=True)
                    if resolved:
                        fetched += 1
                        self._fingerprint_progress["enriched_count"] = fetched
                except Exception:
                    pass

            StorageManager.update_songs_catalog(all_list, str(self.songs_json_path))
            self._fingerprint_progress["status"] = "completed"
            self._fingerprint_progress["progress_percent"] = 100
        except Exception as e:
            logger.error(f"Art fetching failed: {e}")
            self._fingerprint_progress["status"] = f"error: {e}"
        finally:
            self._is_fingerprinting = False

    def start_write_tags_async(self) -> bool:
        """Write metadata directly to MP3/WAV/FLAC tags on disk."""
        if self._is_scanning or self._is_fingerprinting:
            return False
        thread = threading.Thread(
            target=self._run_write_tags_worker,
            daemon=True,
            name="WriteTagsThread"
        )
        thread.start()
        return True

    def _run_write_tags_worker(self):
        self._is_fingerprinting = True
        self._fingerprint_progress = {
            "status": "writing_tags",
            "progress_percent": 0,
            "current_file": "",
            "enriched_count": 0,
        }
        try:
            cached_songs, _, _ = StorageManager.load_cached_library(
                songs_filepath=str(self.songs_json_path),
                unindexed_filepath=str(self.unindexed_json_path),
            )
            all_list = list(cached_songs.values())
            total = len(all_list)
            written = 0

            for idx, song in enumerate(all_list, start=1):
                self._fingerprint_progress["current_file"] = song.file_name
                self._fingerprint_progress["progress_percent"] = int((idx / max(1, total)) * 100)
                try:
                    res = AudioMetadataWriter.write_metadata(song)
                    ok = res[0] if isinstance(res, tuple) else bool(res)
                    if ok:
                        written += 1
                        self._fingerprint_progress["enriched_count"] = written
                except Exception:
                    pass

                try:
                    from media_scanner.metadata import MetadataExtractor
                    MetadataExtractor.evaluate_completeness(song)
                except Exception:
                    pass

            StorageManager.update_songs_catalog(all_list, str(self.songs_json_path))
            self._fingerprint_progress["status"] = "completed"
            self._fingerprint_progress["progress_percent"] = 100
        except Exception as e:
            logger.error(f"Writing tags failed: {e}")
            self._fingerprint_progress["status"] = f"error: {e}"
        finally:
            self._is_fingerprinting = False

    # ── Artwork Extraction & Caching ──────────────────────────────────────────

    @staticmethod
    def _guess_image_mime(data: bytes) -> str:
        if data.startswith(b"\x89PNG\r\n\x1a\n"):
            return "image/png"
        if data.startswith(b"GIF8"):
            return "image/gif"
        if data.startswith(b"BM"):
            return "image/bmp"
        return "image/jpeg"

    @classmethod
    def _extract_flac_picture_payload(cls, block_data: bytes) -> Optional[Tuple[str, bytes]]:
        try:
            if len(block_data) < 32:
                return None
            pos = 0
            pos += 4  # picture type
            mime_len = struct.unpack(">I", block_data[pos:pos + 4])[0]
            pos += 4
            mime = block_data[pos:pos + mime_len].decode("ascii", errors="ignore") or "image/jpeg"
            pos += mime_len
            desc_len = struct.unpack(">I", block_data[pos:pos + 4])[0]
            pos += 4 + desc_len
            pos += 16  # width, height, depth, indexed colors
            if pos + 4 > len(block_data):
                return None
            data_len = struct.unpack(">I", block_data[pos:pos + 4])[0]
            pos += 4
            img_data = block_data[pos:pos + data_len]
            if len(img_data) > 64:
                if not mime.startswith("image/"):
                    mime = cls._guess_image_mime(img_data)
                return mime, img_data
        except Exception:
            pass
        return None

    @classmethod
    def _extract_embedded_art(cls, file_path: str) -> Optional[Tuple[str, bytes]]:
        if not file_path or not os.path.isfile(file_path):
            return None

        # 1. Mutagen (MP3 APIC, FLAC pictures, MP4 covr, OGG/Opus metadata_block_picture)
        try:
            import mutagen
            audio = mutagen.File(file_path)
            if audio is not None:
                # FLAC
                pics = getattr(audio, "pictures", None)
                if pics:
                    chosen = next((p for p in pics if getattr(p, "type", 3) == 3), pics[0])
                    if getattr(chosen, "data", None):
                        mime = getattr(chosen, "mime", "") or cls._guess_image_mime(chosen.data)
                        return mime, bytes(chosen.data)

                tags = getattr(audio, "tags", None)
                if tags:
                    # ID3 APIC frames (MP3 / AIFF)
                    apic_frames = [
                        v for k, v in tags.items()
                        if str(k).startswith("APIC") or getattr(v, "FrameID", "") in ("APIC", "PIC")
                    ]
                    if apic_frames:
                        chosen = next((f for f in apic_frames if getattr(f, "type", 3) == 3), apic_frames[0])
                        data = getattr(chosen, "data", None)
                        if data:
                            mime = getattr(chosen, "mime", "") or cls._guess_image_mime(data)
                            return mime, bytes(data)

                    # MP4 / M4A covr atom
                    if "covr" in tags and tags["covr"]:
                        raw = bytes(tags["covr"][0])
                        if raw:
                            return cls._guess_image_mime(raw), raw

                    # OGG / Opus metadata_block_picture
                    mbp = tags.get("metadata_block_picture") or tags.get("METADATA_BLOCK_PICTURE")
                    if mbp:
                        raw_pic = base64.b64decode(mbp[0])
                        extracted = cls._extract_flac_picture_payload(raw_pic)
                        if extracted:
                            return extracted
        except Exception:
            pass

        # 2. Pure-Python fallback for MP3 ID3v2 APIC and FLAC PICTURE blocks
        ext = os.path.splitext(file_path)[1].lower()
        if ext == ".mp3":
            try:
                with open(file_path, "rb") as f:
                    header = f.read(10)
                    if len(header) >= 10 and header[:3] == b"ID3":
                        ver = header[3]
                        tag_size = (
                            ((header[6] & 0x7F) << 21)
                            | ((header[7] & 0x7F) << 14)
                            | ((header[8] & 0x7F) << 7)
                            | (header[9] & 0x7F)
                        )
                        tag_data = f.read(min(tag_size, 8 * 1024 * 1024))
                        pos = 0
                        if (header[5] & 0x20) and len(tag_data) >= 4:
                            pos += struct.unpack(">I", tag_data[:4])[0]
                        while pos < len(tag_data) - 10:
                            if tag_data[pos] == 0:
                                break
                            if ver == 2:
                                fid = tag_data[pos:pos + 3].decode("ascii", errors="ignore")
                                fsize = struct.unpack(">I", b"\x00" + tag_data[pos + 3:pos + 6])[0]
                                hsz = 6
                            elif ver == 3:
                                fid = tag_data[pos:pos + 4].decode("ascii", errors="ignore")
                                fsize = struct.unpack(">I", tag_data[pos + 4:pos + 8])[0]
                                hsz = 10
                            elif ver >= 4:
                                fid = tag_data[pos:pos + 4].decode("ascii", errors="ignore")
                                sb = tag_data[pos + 4:pos + 8]
                                fsize = ((sb[0] & 0x7F) << 21) | ((sb[1] & 0x7F) << 14) | ((sb[2] & 0x7F) << 7) | (sb[3] & 0x7F)
                                hsz = 10
                            else:
                                break
                            pos += hsz
                            if fsize <= 0 or pos + fsize > len(tag_data):
                                break
                            raw_content = tag_data[pos:pos + fsize]
                            pos += fsize
                            if fid == "APIC" and len(raw_content) > 6:
                                enc = raw_content[0]
                                mime_end = raw_content.find(b"\x00", 1)
                                if mime_end != -1 and mime_end + 2 < len(raw_content):
                                    mime = raw_content[1:mime_end].decode("ascii", errors="ignore") or "image/jpeg"
                                    desc_start = mime_end + 2
                                    if enc in (1, 2):
                                        d_end = raw_content.find(b"\x00\x00", desc_start)
                                        img_start = d_end + 2 if d_end != -1 else desc_start
                                    else:
                                        d_end = raw_content.find(b"\x00", desc_start)
                                        img_start = d_end + 1 if d_end != -1 else desc_start
                                    img_bytes = raw_content[img_start:]
                                    if len(img_bytes) > 64:
                                        if not mime.startswith("image/"):
                                            mime = cls._guess_image_mime(img_bytes)
                                        return mime, img_bytes
            except Exception:
                pass
        elif ext == ".flac":
            try:
                with open(file_path, "rb") as f:
                    if f.read(4) == b"fLaC":
                        while True:
                            hdr = f.read(4)
                            if len(hdr) < 4:
                                break
                            is_last = (hdr[0] & 0x80) != 0
                            btype = hdr[0] & 0x7F
                            blen = (hdr[1] << 16) | (hdr[2] << 8) | hdr[3]
                            if btype == 6 and blen <= 8 * 1024 * 1024:
                                block_data = f.read(blen)
                                extracted = cls._extract_flac_picture_payload(block_data)
                                if extracted:
                                    return extracted
                            else:
                                f.seek(blen, 1)
                            if is_last:
                                break
            except Exception:
                pass

        return None

    def get_artwork_bytes(
        self,
        file_path: str = "",
        artist: str = "",
        album: str = "",
        target_size: int = 200,
    ) -> Optional[Tuple[str, bytes]]:
        """Resolve local song/album artwork bytes (embedded, local cover file, cache, or web URL) and resize for Android 2.3."""
        cache_key = f"{file_path}|{artist.lower().strip()}|{album.lower().strip()}|{target_size}"
        with self._art_cache_lock:
            cached = self._art_cache.get(cache_key)
            if cached is not None:
                self._art_cache.move_to_end(cache_key)
                return cached

        matched_song: Optional[Dict[str, Any]] = None
        all_songs = self.get_songs()
        if file_path:
            norm_target = os.path.normcase(os.path.abspath(file_path)) if os.path.exists(file_path) else file_path.lower()
            for s in all_songs:
                sp = s.get("file_path") or ""
                if sp == file_path or (sp and os.path.normcase(os.path.abspath(sp)) == norm_target):
                    matched_song = s
                    break
        if matched_song is None and (album or artist):
            alb_l = album.strip().lower()
            art_l = artist.strip().lower()
            for s in all_songs:
                s_alb = (s.get("album") or "Unknown Album").strip().lower()
                s_art = (s.get("contributing_artists") or s.get("artist") or "Unknown Artist").strip().lower()
                if alb_l and s_alb == alb_l and (not art_l or s_art == art_l):
                    if self._song_has_art(s) or not matched_song:
                        matched_song = s
                        if self._song_has_art(s):
                            break
                elif not alb_l and art_l and art_l == s_art:
                    if self._song_has_art(s) or not matched_song:
                        matched_song = s
                        if self._song_has_art(s):
                            break

        if matched_song:
            if not file_path:
                file_path = matched_song.get("file_path") or ""
            if not artist:
                artist = matched_song.get("contributing_artists") or matched_song.get("artist") or ""
            if not album:
                album = matched_song.get("album") or ""

        raw_result: Optional[Tuple[str, bytes]] = None

        # 1. Embedded cover art inside the audio file itself
        if file_path:
            raw_result = self._extract_embedded_art(file_path)

        # 2. Local cover image path from catalog / folder / VLC cache
        if raw_result is None:
            candidate_paths = []
            if matched_song and matched_song.get("album_art_path"):
                ap = str(matched_song["album_art_path"])
                if ap.startswith("file:///"):
                    ap = ap[8:].replace("/", os.sep)
                candidate_paths.append(ap)
            if file_path and INDEXER_AVAILABLE:
                local_cov = AlbumArtManager.find_local_artwork(file_path)
                if local_cov:
                    candidate_paths.append(local_cov)
            if INDEXER_AVAILABLE and artist and album:
                vlc_cov = AlbumArtManager.find_vlc_cached_art(artist, album)
                if vlc_cov:
                    candidate_paths.append(vlc_cov)
            for cp in candidate_paths:
                if cp and os.path.isfile(cp):
                    try:
                        with open(cp, "rb") as f:
                            img_data = f.read()
                        if len(img_data) > 64:
                            raw_result = (self._guess_image_mime(img_data), img_data)
                            break
                    except Exception:
                        pass

        # 3. Cached / stored online cover URL
        if raw_result is None:
            web_url = (matched_song.get("album_art_web_url") if matched_song else "") or ""
            if not web_url and INDEXER_AVAILABLE and artist and not artist.lower().startswith("unknown"):
                web_url = AlbumArtManager.get_cached_image_url(artist, album) or ""
            if web_url and web_url.startswith(("http://", "https://")):
                try:
                    import ssl
                    ctx = ssl.create_default_context()
                    ctx.check_hostname = False
                    ctx.verify_mode = ssl.CERT_NONE
                    req = urllib.request.Request(web_url, headers={"User-Agent": "Mozilla/5.0"})
                    with urllib.request.urlopen(req, timeout=6, context=ctx) as resp:
                        img_data = resp.read()
                    if len(img_data) > 64:
                        raw_result = (self._guess_image_mime(img_data), img_data)
                except Exception:
                    pass

        if raw_result is None:
            return None

        mime, raw_bytes = raw_result
        # Downscale & convert to standard baseline JPEG for Android 2.3 heap safety
        try:
            from PySide6.QtGui import QImage
            from PySide6.QtCore import Qt, QByteArray, QBuffer, QIODevice
            qimg = QImage.fromData(raw_bytes)
            if not qimg.isNull():
                if target_size > 0 and (qimg.width() > target_size or qimg.height() > target_size):
                    qimg = qimg.scaled(
                        target_size,
                        target_size,
                        Qt.AspectRatioMode.KeepAspectRatio,
                        Qt.TransformationMode.SmoothTransformation,
                    )
                ba = QByteArray()
                buf = QBuffer(ba)
                buf.open(QIODevice.WriteOnly)
                qimg.save(buf, "JPG", 88)
                converted = bytes(ba)
                if converted:
                    mime, raw_bytes = "image/jpeg", converted
        except Exception:
            pass

        with self._art_cache_lock:
            self._art_cache[cache_key] = (mime, raw_bytes)
            while len(self._art_cache) > 150:
                self._art_cache.popitem(last=False)

        return mime, raw_bytes

    # ── Queue & Playback ──────────────────────────────────────────────────────

    def _build_track_entry(self, file_path: str) -> Optional[Dict[str, Any]]:
        norm_target = os.path.normcase(os.path.abspath(file_path)) if os.path.exists(file_path) else file_path.lower()
        for s in self.get_songs():
            sp = s.get("file_path") or ""
            if sp == file_path or (sp and os.path.normcase(os.path.abspath(sp)) == norm_target):
                return {
                    "file_path": sp,
                    "title": s.get("title") or s.get("file_name") or os.path.splitext(os.path.basename(sp))[0],
                    "artist": s.get("contributing_artists") or s.get("artist") or "Unknown Artist",
                    "album": s.get("album") or "",
                    "duration_formatted": s.get("duration_formatted") or "",
                    "has_art": self._song_has_art(s),
                }
        if os.path.isfile(file_path):
            return {
                "file_path": file_path,
                "title": os.path.splitext(os.path.basename(file_path))[0],
                "artist": "Unknown Artist",
                "album": "",
                "duration_formatted": "",
                "has_art": False,
            }
        return None

    def get_queue(self) -> List[Dict[str, Any]]:
        with self._queue_lock:
            return [dict(item) for item in self._queue]

    def queue_add(self, file_path: str) -> bool:
        entry = self._build_track_entry(file_path)
        if not entry:
            return False
        with self._queue_lock:
            self._queue.append(entry)
        return True

    def queue_remove(self, position: int) -> bool:
        with self._queue_lock:
            if 0 <= position < len(self._queue):
                self._queue.pop(position)
                return True
        return False

    def queue_move(self, from_pos: int, to_pos: int) -> bool:
        with self._queue_lock:
            n = len(self._queue)
            if 0 <= from_pos < n and 0 <= to_pos < n:
                item = self._queue.pop(from_pos)
                self._queue.insert(to_pos, item)
                return True
        return False

    def play_queue_index(self, position: int) -> bool:
        item = None
        with self._queue_lock:
            if 0 <= position < len(self._queue):
                item = self._queue.pop(position)
        if not item:
            return False
        return self.play_file(item["file_path"])

    def play_next_in_queue(self) -> bool:
        item = None
        with self._queue_lock:
            if self._queue:
                item = self._queue.pop(0)
        if item:
            return self.play_file(item["file_path"])
        self.stop()
        return False

    def play_collection(self, artist: str = "", album: str = "") -> bool:
        """Play the first matching track and replace upcoming queue with the rest of the album/artist tracks."""
        alb_l = album.strip().lower()
        art_l = artist.strip().lower()
        matched: List[Dict[str, Any]] = []
        for s in self.get_songs():
            s_alb = (s.get("album") or "Unknown Album").strip().lower()
            s_art = (s.get("contributing_artists") or s.get("artist") or "Unknown Artist").strip().lower()
            if alb_l and s_alb != alb_l:
                continue
            if art_l and art_l != s_art and art_l not in s_art:
                continue
            sp = s.get("file_path") or ""
            if sp and os.path.isfile(sp):
                matched.append({
                    "file_path": sp,
                    "title": s.get("title") or s.get("file_name") or os.path.splitext(os.path.basename(sp))[0],
                    "artist": s.get("contributing_artists") or s.get("artist") or "Unknown Artist",
                    "album": s.get("album") or "",
                    "duration_formatted": s.get("duration_formatted") or "",
                    "has_art": self._song_has_art(s),
                })
        if not matched:
            return False
        first = matched[0]
        with self._queue_lock:
            self._queue = matched[1:]
        return self.play_file(first["file_path"])

    def _ensure_playback_monitor(self) -> None:
        if self._playback_monitor_started:
            return
        self._playback_monitor_started = True
        t = threading.Thread(target=self._playback_monitor_loop, daemon=True, name="LocalPlaybackMonitor")
        t.start()

    def _playback_monitor_loop(self) -> None:
        while True:
            time.sleep(0.8)
            try:
                if not self._current_track or self._is_paused or not self._player:
                    continue
                playing_now = self._player.is_playing()
                if playing_now:
                    self._track_started_playing = True
                    continue
                if self._track_started_playing or (time.time() - self._play_start_ts > 2.5):
                    next_item = None
                    with self._queue_lock:
                        if self._queue:
                            next_item = self._queue.pop(0)
                    if next_item:
                        self.play_file(next_item["file_path"])
                    else:
                        self._current_track = None
                        self._track_started_playing = False
            except Exception:
                pass

    def _ensure_player(self) -> BaseAudioPlayer:
        if self._player is None:
            self._player = get_best_player(preferred_backend="vlc")
        return self._player

    def play_file(self, file_path: str) -> bool:
        """Play a local audio track on the Media Center and pause Spotify."""
        if not os.path.isfile(file_path):
            logger.error(f"Cannot play missing file: {file_path}")
            return False

        # Mutual Pause: Pause Spotify so playback doesn't conflict
        try:
            from backend.spotify_control import SpotifyControl
            SpotifyControl.pause()
        except Exception:
            pass

        try:
            player = self._ensure_player()
            if player.load(file_path):
                self._is_paused = False
                self._track_started_playing = False
                self._play_start_ts = time.time()
                player.play()
                self._ensure_playback_monitor()

                entry = self._build_track_entry(file_path)
                self._current_track = entry or {
                    "file_path": file_path,
                    "title": os.path.splitext(os.path.basename(file_path))[0],
                    "artist": "",
                    "album": "",
                    "duration_formatted": "",
                    "has_art": False,
                }
                return True
        except Exception as e:
            logger.error(f"Playback failed via engine: {e}")
            # Fallback to system default audio player on Windows
            try:
                os.startfile(file_path)
                self._is_paused = False
                self._current_track = {
                    "file_path": file_path,
                    "title": os.path.basename(file_path),
                    "artist": "Local Audio",
                    "album": "",
                    "duration_formatted": "",
                    "has_art": False,
                }
                return True
            except Exception as e2:
                logger.error(f"os.startfile fallback also failed: {e2}")

        return False

    def pause(self):
        self._is_paused = True
        if self._player:
            self._player.pause()

    def resume(self):
        # Mutual Pause: Pause Spotify when local resumes
        try:
            from backend.spotify_control import SpotifyControl
            SpotifyControl.pause()
        except Exception:
            pass

        self._is_paused = False
        if self._player:
            self._player.play()
            self._ensure_playback_monitor()

    def stop(self):
        self._is_paused = False
        self._track_started_playing = False
        if self._player:
            self._player.stop()
            self._current_track = None

    def set_volume(self, vol: int):
        if self._player:
            self._player.set_volume(vol)

    def get_player_status(self) -> Dict[str, Any]:
        """Return current local playback status."""
        is_playing = False
        pos = 0.0
        dur = 0.0
        vol = 80

        if self._player:
            try:
                is_playing = self._player.is_playing()
                pos = self._player.get_position()
                dur = self._player.get_duration()
                vol = self._player.get_volume()
            except Exception:
                pass

        with self._queue_lock:
            q_len = len(self._queue)

        return {
            "playing": is_playing,
            "position": round(pos, 1),
            "duration": round(dur, 1),
            "volume": vol,
            "current_track": self._current_track,
            "queue_count": q_len,
        }

    # ── GUI Launcher (Background/Headless compatibility) ──────────────────────

    def launch_gui(self) -> bool:
        """Launch PyMusicIndexer's desktop player in a subprocess."""
        main_script = self.indexer_dir / "main.py"
        if not main_script.exists():
            return False

        try:
            if self._gui_process is not None and self._gui_process.poll() is None:
                return True

            self._gui_process = subprocess.Popen(
                [sys.executable, str(main_script)],
                cwd=str(self.indexer_dir),
            )
            return True
        except Exception as e:
            logger.error(f"Failed to launch PyMusicIndexer GUI: {e}")
            return False
