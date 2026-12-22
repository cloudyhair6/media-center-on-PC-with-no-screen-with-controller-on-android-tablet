import httpx
import asyncio
import logging
import re
from datetime import datetime, timezone

logger = logging.getLogger("base_fetcher")

# --------------------------------------------------------------------------- #
# Shared async HTTP client — one instance reused across all fetchers.
# Keeps TCP connections alive (connection pooling) and sets a browser-like UA.
# --------------------------------------------------------------------------- #
_SHARED_CLIENT: httpx.AsyncClient | None = None

def get_http_client() -> httpx.AsyncClient:
    global _SHARED_CLIENT
    if _SHARED_CLIENT is None or _SHARED_CLIENT.is_closed:
        _SHARED_CLIENT = httpx.AsyncClient(
            timeout=httpx.Timeout(connect=5.0, read=10.0, write=5.0, pool=2.0),
            limits=httpx.Limits(max_connections=20, max_keepalive_connections=10),
            headers={
                "User-Agent": (
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                    "AppleWebKit/537.36 (KHTML, like Gecko) "
                    "Chrome/124.0.0.0 Safari/537.36"
                ),
                "Accept-Language": "en-US,en;q=0.9",
            },
            follow_redirects=True,
        )
    return _SHARED_CLIENT


def build_result(
    source: str,
    artist: str,
    title: str,
    lyrics: str | None = None,
    timed_lyrics: list | None = None,
    has_timestamps: bool = False,
    **extra,
) -> dict:
    """
    Canonical response shape for every fetcher.
    Centralising this prevents subtle key-name differences from
    breaking the validator / sentiment analyser downstream.
    """
    result = {
        "source": source,
        "artist": artist,
        "title": title,
        "lyrics": lyrics,
        "hasTimestamps": has_timestamps,
        "timestamp": datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S"),
    }
    if timed_lyrics:
        result["timed_lyrics"] = timed_lyrics
        result["hasTimestamps"] = True
    result.update(extra)
    return result


# --------------------------------------------------------------------------- #
# Shared LRC parser — supports single/multi-timestamp, [m:ss], [mm:ss:xx],
# [hh:mm:ss.xx], [mm:ss,xxx], inline <mm:ss.xx> eLRC tags, and [offset:+/-ms]
# --------------------------------------------------------------------------- #
_LRC_LEADING_TAG_RE = re.compile(r"^\s*\[([^\]]+)\]")
_LRC_INLINE_WORD_TAG_RE = re.compile(r"<\d{1,3}:\d{2}(?:[.,:]\d{1,3})?>")
_LRC_INLINE_BRACKET_TAG_RE = re.compile(r"\[\d{1,3}:\d{2}(?::\d{2})?(?:[.,:]\d{1,3})?\]")
_LRC_OFFSET_RE = re.compile(r"^\s*offset\s*:\s*([+-]?\d+)\s*$", re.IGNORECASE)
_LRC_META_RE = re.compile(r"^\s*(?:[a-zA-Z]{1,12}\s*:.*|#.*)$")
_LRC_TS_BODY_RE = re.compile(r"^(\d{1,3}):(\d{2})(?:([:.,])(\d{1,3}))?(?:([.,])(\d{1,3}))?$")

def _parse_lrc_timestamp_ms(body: str, prefer_hms: bool = False) -> int | None:
    """Parse LRC timestamp body (inside [...]) to milliseconds, or None if not a timestamp."""
    s = (body or "").strip().replace("..", ".").replace(",", ".")
    if not s:
        return None
    parts = s.split(":")
    try:
        if len(parts) == 2:
            mins = int(parts[0].strip())
            secs = float(parts[1].strip())
            if mins < 0 or secs < 0:
                return None
            return int(round((mins * 60.0 + secs) * 1000.0))
        if len(parts) == 3:
            p0, p1, p2 = parts[0].strip(), parts[1].strip(), parts[2].strip()
            # Explicit hh:mm:ss.frac if fractional decimal exists in third field
            if "." in p2:
                hrs = int(p0)
                mins = int(p1)
                secs = float(p2)
                return int(round((hrs * 3600.0 + mins * 60.0 + secs) * 1000.0))
            a, b, c = int(p0), int(p1), int(p2)
            # In standard music LRC, [mm:ss:xx] uses 2-3 digit centiseconds/ms after second colon
            if not prefer_hms or c >= 60:
                frac = float(f"0.{p2}") if len(p2) <= 3 else (c / 1000.0)
                return int(round((a * 60.0 + b + frac) * 1000.0))
            return int(round((a * 3600.0 + b * 60.0 + c) * 1000.0))
    except ValueError:
        return None
    return None

def strip_lrc_timestamps(lrc_text: str) -> str:
    """Extract clean plain-text lyrics from any LRC/enhanced-LRC string."""
    plain_lines = []
    for raw_line in (lrc_text or "").lstrip("\ufeff").splitlines():
        line = raw_line.strip()
        if not line:
            continue
        ts_count = 0
        pos = 0
        skip_meta = False
        while True:
            m = _LRC_LEADING_TAG_RE.match(line[pos:])
            if not m:
                break
            tag_body = m.group(1)
            if _parse_lrc_timestamp_ms(tag_body) is not None:
                ts_count += 1
                pos += m.end()
            elif ts_count == 0 and (_LRC_OFFSET_RE.match(tag_body) or _LRC_META_RE.match(tag_body)):
                pos += m.end()
                if not line[pos:].strip():
                    skip_meta = True
                    break
            else:
                break
        if skip_meta:
            continue
        clean = _LRC_INLINE_WORD_TAG_RE.sub("", line[pos:])
        clean = _LRC_INLINE_BRACKET_TAG_RE.sub("", clean)
        clean = re.sub(r"\s+", " ", clean).strip()
        if clean:
            plain_lines.append(clean)
    return "\n".join(plain_lines)

def parse_lrc(lrc_text: str, total_duration_ms: int | None = None) -> list:
    """Parse LRC-format timestamped lyrics into a sorted list of timed line dicts."""
    lines = (lrc_text or "").lstrip("\ufeff").splitlines()
    offset_ms = 0
    prefer_hms = bool(total_duration_ms and total_duration_ms >= 3600000)
    parsed = []

    for raw_line in lines:
        line = raw_line.strip()
        if not line:
            continue
        timestamps = []
        pos = 0
        skip_line = False
        while True:
            m = _LRC_LEADING_TAG_RE.match(line[pos:])
            if not m:
                break
            tag_body = m.group(1)
            off_m = _LRC_OFFSET_RE.match(tag_body)
            if off_m:
                try:
                    offset_ms = int(off_m.group(1))
                except ValueError:
                    pass
                pos += m.end()
                if not line[pos:].strip():
                    skip_line = True
                    break
                continue
            ts_ms = _parse_lrc_timestamp_ms(tag_body, prefer_hms=prefer_hms)
            if ts_ms is not None:
                timestamps.append(ts_ms)
                pos += m.end()
                continue
            if not timestamps and _LRC_META_RE.match(tag_body):
                pos += m.end()
                if not line[pos:].strip():
                    skip_line = True
                    break
                continue
            break

        if skip_line or not timestamps:
            continue

        text = _LRC_INLINE_WORD_TAG_RE.sub("", line[pos:])
        text = _LRC_INLINE_BRACKET_TAG_RE.sub("", text)
        text = re.sub(r"\s+", " ", text).strip()
        if text:
            for ts_ms in timestamps:
                adjusted_ms = max(0, ts_ms - offset_ms)
                parsed.append({"text": text, "start_time": adjusted_ms, "end_time": None})

    # Sort ascending by timestamp (stable sort keeps lyric ordering on ties)
    parsed.sort(key=lambda e: e["start_time"])

    # Fill end_times from next line's start after sorting
    for i, entry in enumerate(parsed):
        if i + 1 < len(parsed):
            entry["end_time"] = parsed[i + 1]["start_time"]
        else:
            entry["end_time"] = (
                total_duration_ms if total_duration_ms
                else entry["start_time"] + 4000
            )
        entry["id"] = f"lrc_{i}"

    return parsed


# --------------------------------------------------------------------------- #
# Base class
# --------------------------------------------------------------------------- #
class BaseFetcher:
    """
    Abstract base fetcher.

    Subclasses implement `fetch(artist, song, timestamps)` and should:
      - Use `get_http_client()` for all HTTP calls (async).
      - Return `build_result(...)` so the shape is always consistent.
      - Catch and log their own exceptions, returning None on failure.
    """

    source_name: str = "unknown"

    def fetch(self, artist: str, song: str, timestamps: bool = False):
        """Override in subclass. May be sync or async."""
        raise NotImplementedError
