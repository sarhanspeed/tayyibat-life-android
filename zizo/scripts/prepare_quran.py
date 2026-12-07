#!/usr/bin/env python3
"""Pack the complete verified Uthmani Quran in the Android APK for offline reading.

The build is deliberately blocked if the downloaded text is incomplete or malformed.
Data is never edited or inferred; only compact, lossless metadata packing is applied.
"""
from __future__ import annotations

import hashlib
import json
import pathlib
import sys
import urllib.request
from urllib.error import URLError, HTTPError

SOURCE_URLS = [
    "https://api.alquran.cloud/v1/quran/quran-uthmani",
    "https://alquran.api.islamic.network/v1/quran/quran-uthmani",
]
ROOT = pathlib.Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "src" / "main" / "assets" / "quran-data.js"


def validate_and_pack(data: dict) -> dict:
    surahs = data.get("data", {}).get("surahs")
    if not isinstance(surahs, list) or len(surahs) != 114:
        raise ValueError(f"Expected 114 complete surahs, got {type(surahs).__name__} with length {len(surahs) if isinstance(surahs, list) else 'unknown'}")
    meta, verses, pages = [], [], set()
    expected_global_number = 1
    for number, surah in enumerate(surahs, 1):
        if int(surah.get("number", -1)) != number:
            raise ValueError(f"Surah sequence wrong: {number}")
        name = surah.get("name")
        if not isinstance(name, str) or len(name.strip()) < 3:
            raise ValueError(f"Missing surah name: {number}")
        ayahs = surah.get("ayahs")
        if not isinstance(ayahs, list) or not ayahs:
            raise ValueError(f"Surah {number} incomplete")
        if int(surah.get("numberOfAyahs", len(ayahs))) != len(ayahs):
            raise ValueError(f"Surah {number}: wrong ayah count")
        meta.append([number, name])
        for position, ayah in enumerate(ayahs, 1):
            global_number = ayah.get("number")
            p = ayah.get("page")
            juz = ayah.get("juz")
            verse = ayah.get("text")
            if not (
                global_number == expected_global_number and
                ayah.get("numberInSurah") == position and
                isinstance(p, int) and 1 <= p <= 604 and
                isinstance(juz, int) and 1 <= juz <= 30 and
                isinstance(verse, str) and len(verse.strip()) >= 2
            ):
                raise ValueError(f"Invalid verse data in surah {number}:{position}")
            verses.append([global_number, number, position, p, juz, verse])
            pages.add(p)
            expected_global_number += 1
    if len(verses) != 6236 or expected_global_number != 6237:
        raise ValueError(f"Incomplete Quran: {len(verses)} verses")
    if pages != set(range(1, 605)):
        raise ValueError(f"Missing mushaf pages: {sorted(set(range(1, 605)) - pages)[:12]}")
    if len(surahs[0]["ayahs"]) != 7 or len(surahs[-1]["ayahs"]) != 6:
        raise ValueError("Boundary surah verses mismatch")
    return {"edition": "quran-uthmani", "surahs": meta, "verses": verses}


def main() -> None:
    last_error = None
    for url in SOURCE_URLS:
        try:
            print(f"Downloading verified Quran text from {url}", flush=True)
            req = urllib.request.Request(
                url,
                headers={
                    "Accept": "application/json",
                    "User-Agent": "RihlatMuslim-QuranOfflineBuild/3.1 (+github-actions)"
                }
            )
            with urllib.request.urlopen(req, timeout=35) as response:
                source_bytes = response.read(9500000)
            if len(source_bytes) > 9000000:
                raise ValueError("Source response exceeded data size limit")
            source_hash = hashlib.sha256(source_bytes).hexdigest()
            data = json.loads(source_bytes.decode("utf-8-sig"))
            payload = validate_and_pack(data)
            js_payload = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/")
            OUTPUT.parent.mkdir(parents=True, exist_ok=True)
            OUTPUT.write_text(
                "/* Offline Quran, source: " + url + "; SHA256: " + source_hash + " */\n" +
                "window.RihlatQuranDB=" + js_payload + ";\n",
                encoding="utf-8"
            )
            print(f"Offline Quran packed successfully: {len(payload['surahs'])} surahs, {len(payload['verses'])} ayahs, 604 pages; {OUTPUT.stat().st_size} bytes")
            print(f"Source SHA256: {source_hash}", flush=True)
            return
        except (ValueError, OSError, URLError, HTTPError, KeyError, TypeError) as exc:
            last_error = exc
            print(f"Source failed validation/download: {type(exc).__name__}: {exc}", file=sys.stderr, flush=True)
    raise SystemExit("Unable to package a COMPLETE Quran. No potentially incomplete APK will be released. " + str(last_error))


if __name__ == "__main__":
    main()
