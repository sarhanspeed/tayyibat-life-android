#!/usr/bin/env python3
"""Bundle the publisher's unmodified Al-Muyassar tafsir with rigorous verse mapping.

Provenance: QuranEnc.com, publisher KFGQPC, edition arabic_moyassar V1.0.1.
Download officially permitted with verbatim republication, source/version credit,
no inappropriate advertising, and update upon source-version changes.
See https://quranenc.com/ar/home/api and docs/TAFSIR_SOURCE_V36_AR.md.
"""
from __future__ import annotations
import hashlib
import io
import json
from pathlib import Path
import sqlite3
import sys
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1]
QURAN = ROOT / "src/main/assets/quran-data.js"
TARGET = ROOT / "src/main/assets/tafsir-data.js"
EDITION = "arabic_moyassar"
EDITION_VERSION = "1.0.1"
OFFICIAL = "https://quranenc.com/downloads/sqlite/arabic_moyassar.zip"
EXPECTED_ARCHIVE_SHA256 = "049132bb6f4671250c7f23104dad26e34e6de71c2e279699fb0312519e5a7833"
EXPECTED_SIZE = 6236
MAX_ARCHIVE_BYTES = 2_000_000


def load_quran() -> dict:
    raw = QURAN.read_text(encoding="utf-8")
    marker = "window.RihlatQuranDB="
    if marker not in raw:
        raise ValueError("Missing offline Quran payload; run prepare_quran.py first")
    payload = json.loads(raw.split(marker, 1)[1].rstrip().removesuffix(";"))
    if (payload.get("edition") != "quran-uthmani"
            or len(payload.get("verses", [])) != EXPECTED_SIZE
            or len(payload.get("surahs", [])) != 114):
        raise ValueError("Quran incomplete; tafsir cannot be joined safely")
    for expected, row in enumerate(payload["verses"], 1):
        if row[0] != expected:
            raise ValueError("Nonsequential Quran verse ID: " + str(expected))
    return payload


def retrieve_official_archive() -> bytes:
    request = urllib.request.Request(
        OFFICIAL,
        headers={"User-Agent": "RihlatMuslim/3.6 (verified publisher tafsir; QuranEnc attribution)"},
    )
    with urllib.request.urlopen(request, timeout=40) as response:
        data = response.read(MAX_ARCHIVE_BYTES + 1)
    if len(data) > MAX_ARCHIVE_BYTES or not zipfile.is_zipfile(io.BytesIO(data)):
        raise ValueError("Unexpected tafsir archive format or size")
    digest = hashlib.sha256(data).hexdigest()
    if digest != EXPECTED_ARCHIVE_SHA256:
        raise ValueError(
            "Publisher tafsir archive has CHANGED. Manual source/version review is "
            "required to update the approved SHA-256. Seen: " + digest
        )
    return data


def package(quran: dict, zipped: bytes) -> dict:
    with zipfile.ZipFile(io.BytesIO(zipped)) as archive:
        names = archive.namelist()
        if names != [EDITION + ".sqlite"]:
            raise ValueError("Unexpected publisher archive files: " + repr(names))
        data = archive.read(names[0])
    # Python's sqlite deserialize is available on GitHub's Ubuntu 24.04 runtime.
    db = sqlite3.connect(":memory:")
    try:
        db.deserialize(data)
        db.execute("PRAGMA query_only=ON")
        columns = [x[1] for x in db.execute("PRAGMA table_info(translations)").fetchall()]
        if columns != ["id", "sura", "aya", "translation", "footnotes"]:
            raise ValueError("Unexpected publisher schema: " + str(columns))
        rows = db.execute(
            "SELECT id,sura,aya,translation,footnotes FROM translations ORDER BY id"
        ).fetchall()
    finally:
        db.close()
    if len(rows) != EXPECTED_SIZE:
        raise ValueError("Incomplete tafsir " + str(len(rows)) + "/" + str(EXPECTED_SIZE))
    output = []
    for expected, ((ident,sura,aya,text,footnotes),quran_row) in enumerate(
        zip(rows,quran["verses"]),1
    ):
        if (ident != expected or sura != quran_row[1] or aya != quran_row[2]
                or not isinstance(text,str) or len(text.strip()) < 4
                or footnotes is None or not isinstance(footnotes,str)):
            raise ValueError(
                "Official QuranEnc tafsir verse mismatch at ID "
                + str(expected) + " (" + str(sura) + ":" + str(aya) + ")"
            )
        # Preserve original full text and footnotes byte-for-character after JSON decode.
        output.append([sura,aya,text,footnotes])
    return {
        "edition": EDITION,
        "version": EDITION_VERSION,
        "title": "التفسير الميسّر",
        "publisher": "مجمع الملك فهد لطباعة المصحف الشريف",
        "source": "QuranEnc.com",
        "sourceUrl": "https://quranenc.com/ar/browse/arabic_moyassar/",
        "archiveSha256": EXPECTED_ARCHIVE_SHA256,
        "rows": output,
    }


def main() -> None:
    quran = load_quran()
    packed = package(quran, retrieve_official_archive())
    js = "/* Al-Muyassar tafsir, unmodified, QuranEnc.com V1.0.1, published by KFGQPC. */\n"
    js += "window.RihlatTafsirDB=" + json.dumps(
        packed, ensure_ascii=False, separators=(",", ":")
    ).replace("</", "<\\/") + ";\n"
    TARGET.write_text(js, encoding="utf-8")
    print("Verified official Al-Muyassar tafsir:",
          len(packed["rows"]), "verses, 114 surahs, version", EDITION_VERSION,
          "packaged bytes", TARGET.stat().st_size, "sha256", EXPECTED_ARCHIVE_SHA256)


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        sys.exit("CRITICAL - stop APK build rather than ship incorrect tafsir: " + str(error))
