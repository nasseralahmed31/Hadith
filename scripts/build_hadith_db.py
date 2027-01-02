#!/usr/bin/env python3
"""
Builds the unified, indexed, deduplicated SQLite database `mishkat_hadiths.db`
from `catalog.json.gz`, `manifest.json`, and `collections/`, then compresses it
with Gzip to `app/src/main/assets/data/mishkat_hadiths.db.gz_dat`.

Uses `.gz_dat` (not `.gz`) so Android AAPT2 does NOT auto-decompress the asset
during APK packaging.

Usage:
    python3 scripts/build_hadith_db.py [--source-dir <path>] [--output <path>]
"""

import argparse
import gzip
import json
import os
import re
import sqlite3
import sys
import tempfile
from pathlib import Path

DB_SCHEMA_VERSION = 1
DEFAULT_SOURCE_DIR = Path("app/src/main/assets/data")
DEFAULT_OUTPUT = Path("app/src/main/assets/data/mishkat_hadiths.db.gz_dat")


def extract_page_code(page_path: str) -> str:
    """Extracts '0001' from 'collections/bukhari/pages/1/0001.json'."""
    name = Path(page_path).name
    if name.endswith(".json"):
        return name[:-5]
    return name


def load_manifest(source_dir: Path) -> dict:
    manifest_path = source_dir / "manifest.json"
    if not manifest_path.is_file():
        raise FileNotFoundError(f"manifest.json not found at {manifest_path}")
    with manifest_path.open("r", encoding="utf-8") as f:
        return json.load(f)


def load_catalog(source_dir: Path) -> list:
    gz_path = source_dir / "catalog.json.gz"
    raw_path = source_dir / "catalog.json"
    if gz_path.is_file():
        with gzip.open(gz_path, "rt", encoding="utf-8") as f:
            return json.load(f)
    if raw_path.is_file():
        with raw_path.open("r", encoding="utf-8") as f:
            return json.load(f)
    raise FileNotFoundError(f"Neither {gz_path} nor {raw_path} exists")


def build_db(source_dir: Path, output_gz_dat: Path) -> None:
    manifest = load_manifest(source_dir)
    catalog = load_catalog(source_dir)
    total_catalog = len(catalog)
    print(f"[1/6] Loaded manifest ({len(manifest.get('collections', []))} collections) and catalog ({total_catalog} hadiths)")

    # Index extra per-page metadata (`in_book_reference`, `book_number`) and collection index.json data
    collections_dir = source_dir / "collections"
    page_extra_by_uid: dict[str, tuple[str, str]] = {}
    collections_rows = []
    books_rows = []

    for col_order, col in enumerate(manifest.get("collections", [])):
        cid = col["id"]
        name_ar = col.get("name_ar") or col.get("name") or cid
        name_en = col.get("name") or ""
        idx_path = collections_dir / cid / "index.json"
        idx_data = {}
        if idx_path.is_file():
            with idx_path.open("r", encoding="utf-8") as f:
                idx_data = json.load(f)

        books = idx_data.get("books", [])
        col_hadith_count = int(col.get("hadith_count") or idx_data.get("hadith_count") or 0)
        col_book_count = int(col.get("book_count") or len(books))
        metadata = json.dumps(
            {k: v for k, v in idx_data.items() if k not in ("books", "id", "name_ar", "hadith_count")},
            ensure_ascii=False,
            separators=(",", ":"),
        )
        collections_rows.append((cid, name_ar, name_en, col_book_count, col_hadith_count, col_order, metadata))

        for book_order, book in enumerate(books):
            bkey = str(book.get("key", ""))
            btitle = book.get("name_ar") or book.get("name") or f"الكتاب {bkey}"
            bname_en = book.get("name") or ""
            pages = book.get("pages", []) or []
            short_pages = [extract_page_code(p) for p in pages]
            pages_json = json.dumps(short_pages, ensure_ascii=False, separators=(",", ":"))
            b_hadith_count = int(book.get("hadith_count") or 0)
            books_rows.append((cid, bkey, btitle, bname_en, book_order, len(short_pages), b_hadith_count, pages_json))

            for page_rel in pages:
                page_file = source_dir / page_rel
                if not page_file.is_file():
                    continue
                with page_file.open("r", encoding="utf-8") as pf:
                    page_items = json.load(pf)
                for h in page_items:
                    uid = h.get("uid") or ""
                    if uid:
                        page_extra_by_uid[uid] = (
                            (h.get("in_book_reference") or "").strip(),
                            (str(h.get("book_number") or "")).strip(),
                        )

    print(f"[2/6] Parsed {len(collections_rows)} collections, {len(books_rows)} books, {len(page_extra_by_uid)} page metadata records")

    # Build temporary SQLite DB
    with tempfile.TemporaryDirectory() as tmp_dir:
        db_path = Path(tmp_dir) / "mishkat_hadiths.db"
        conn = sqlite3.connect(str(db_path))
        conn.execute("PRAGMA page_size = 4096;")
        conn.execute("PRAGMA journal_mode = OFF;")
        conn.execute("PRAGMA synchronous = OFF;")

        cur = conn.cursor()
        cur.executescript(
            """
            CREATE TABLE meta (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            );

            CREATE TABLE collections (
                cid TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                name_en TEXT NOT NULL DEFAULT '',
                total_books INTEGER NOT NULL DEFAULT 0,
                total_hadiths INTEGER NOT NULL DEFAULT 0,
                col_order INTEGER NOT NULL DEFAULT 0,
                metadata TEXT NOT NULL DEFAULT '{}'
            );

            CREATE TABLE books (
                cid TEXT NOT NULL,
                bkey TEXT NOT NULL,
                title TEXT NOT NULL,
                name_en TEXT NOT NULL DEFAULT '',
                book_order INTEGER NOT NULL DEFAULT 0,
                total_pages INTEGER NOT NULL DEFAULT 0,
                total_hadiths INTEGER NOT NULL DEFAULT 0,
                pages_json TEXT NOT NULL DEFAULT '[]',
                PRIMARY KEY (cid, bkey)
            );

            CREATE TABLE hadiths (
                row_id INTEGER PRIMARY KEY,
                id TEXT UNIQUE NOT NULL,
                ext_id TEXT NOT NULL,
                cid TEXT NOT NULL,
                bkey TEXT NOT NULL,
                book_num TEXT NOT NULL DEFAULT '',
                page TEXT NOT NULL,
                page_idx INTEGER NOT NULL,
                hadith_num TEXT NOT NULL DEFAULT '',
                narrator TEXT NOT NULL DEFAULT '',
                isnad TEXT NOT NULL DEFAULT '',
                matn TEXT NOT NULL DEFAULT '',
                close TEXT NOT NULL DEFAULT '',
                in_book_ref TEXT NOT NULL DEFAULT '',
                grade TEXT NOT NULL DEFAULT '',
                enc TEXT NOT NULL DEFAULT '',
                tids TEXT NOT NULL DEFAULT ''
            );

            CREATE VIRTUAL TABLE hadiths_fts USING fts4(
                content="",
                norm,
                tokenize=unicode61
            );
            """
        )

        cur.executemany(
            "INSERT INTO collections (cid, title, name_en, total_books, total_hadiths, col_order, metadata) VALUES (?,?,?,?,?,?,?)",
            collections_rows,
        )
        cur.executemany(
            "INSERT INTO books (cid, bkey, title, name_en, book_order, total_pages, total_hadiths, pages_json) VALUES (?,?,?,?,?,?,?,?)",
            books_rows,
        )

        hadith_rows = []
        fts_rows = []
        for row_id, item in enumerate(catalog, start=1):
            uid = (item.get("uid") or "").strip()
            ext_id = (item.get("id") or uid).strip()
            cid = (item.get("cid") or "").strip()
            bkey = (item.get("bkey") or "").strip()
            page_code = extract_page_code(item.get("page") or "0001")
            page_idx = int(item.get("idx") or 0)
            hadith_num = str(item.get("num") or "").strip()
            narrator = (item.get("nar") or "").strip()
            isnad = (item.get("isnad") or "").strip()
            matn = (item.get("matn") or "").strip()
            close = (item.get("close") or "").strip()
            txt = (item.get("txt") or "").strip()

            # Preserve full text for records (like hisn) where matn & isnad were empty in source
            # without storing a duplicate `txt` column!
            if not matn and not isnad and txt:
                matn = txt

            in_book_ref, book_num = page_extra_by_uid.get(uid, ("", bkey))
            if not book_num and bkey != "general" and bkey != "introduction":
                book_num = bkey

            grade = (item.get("grd") or "").strip()
            enc = (item.get("enc") or "").strip()
            tids_list = [t.strip() for t in (item.get("tids") or []) if t and t.strip()]
            tids = ",".join(tids_list)

            # Deduplicate whitespace in norm for compact FTS4 index
            raw_norm = re.sub(r"\s+", " ", (item.get("norm") or "").strip())

            hadith_rows.append((
                row_id,
                uid,
                ext_id,
                cid,
                bkey,
                book_num,
                page_code,
                page_idx,
                hadith_num,
                narrator,
                isnad,
                matn,
                close,
                in_book_ref,
                grade,
                enc,
                tids,
            ))
            fts_rows.append((row_id, raw_norm))

        print(f"[3/6] Inserting {len(hadith_rows)} hadiths and FTS4 index entries...")
        cur.executemany(
            """
            INSERT INTO hadiths (
                row_id, id, ext_id, cid, bkey, book_num, page, page_idx,
                hadith_num, narrator, isnad, matn, close, in_book_ref,
                grade, enc, tids
            ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,
            hadith_rows,
        )
        cur.executemany(
            "INSERT INTO hadiths_fts (rowid, norm) VALUES (?,?)",
            fts_rows,
        )

        # Metadata
        cur.executemany(
            "INSERT INTO meta (key, value) VALUES (?,?)",
            [
                ("schema_version", str(DB_SCHEMA_VERSION)),
                ("total_hadiths", str(len(hadith_rows))),
                ("total_collections", str(len(collections_rows))),
                ("total_books", str(len(books_rows))),
            ],
        )

        print("[4/6] Creating indexes...")
        cur.executescript(
            """
            CREATE INDEX idx_hadiths_cid_bkey_page ON hadiths(cid, bkey, page, page_idx);
            CREATE INDEX idx_hadiths_cid ON hadiths(cid);
            CREATE INDEX idx_hadiths_ext_id ON hadiths(ext_id);
            CREATE INDEX idx_hadiths_num ON hadiths(hadith_num);
            CREATE INDEX idx_books_cid_order ON books(cid, book_order);
            """
        )

        # Optimize FTS4 segment merging before VACUUM
        cur.execute("INSERT INTO hadiths_fts(hadiths_fts) VALUES('optimize');")
        conn.commit()

        print("[5/6] Running VACUUM and ANALYZE...")
        cur.execute("ANALYZE;")
        cur.execute("VACUUM;")
        conn.commit()

        # Verify integrity and exact counts
        db_hadiths = cur.execute("SELECT COUNT(*) FROM hadiths").fetchone()[0]
        db_fts = cur.execute("SELECT COUNT(*) FROM hadiths_fts_docsize").fetchone()[0]
        db_cols = cur.execute("SELECT COUNT(*) FROM collections").fetchone()[0]
        db_books = cur.execute("SELECT COUNT(*) FROM books").fetchone()[0]
        # Smoke-test FTS4 MATCH query on contentless index (FTS4 matches whole tokens)
        fts_sample = cur.execute(
            "SELECT COUNT(*) FROM hadiths_fts WHERE hadiths_fts MATCH 'بالنيات'"
        ).fetchone()[0]
        fts_sample2 = cur.execute(
            "SELECT COUNT(*) FROM hadiths_fts WHERE hadiths_fts MATCH 'الاعمال'"
        ).fetchone()[0]
        conn.close()

        assert db_hadiths == total_catalog, f"Hadith count mismatch: DB={db_hadiths} != catalog={total_catalog}"
        assert db_fts == total_catalog, f"FTS count mismatch: FTS={db_fts} != catalog={total_catalog}"
        assert fts_sample > 0, "FTS4 smoke test returned 0 matches for 'بالنيات'"
        assert fts_sample2 > 0, "FTS4 smoke test returned 0 matches for 'الاعمال'"

        raw_size = db_path.stat().st_size

        print(f"[6/6] Compressing to {output_gz_dat} (Gzip level 9)...")
        output_gz_dat.parent.mkdir(parents=True, exist_ok=True)
        with db_path.open("rb") as src, gzip.open(output_gz_dat, "wb", compresslevel=9) as dst:
            while True:
                chunk = src.read(1024 * 1024)
                if not chunk:
                    break
                dst.write(chunk)

        gz_size = output_gz_dat.stat().st_size
        print("\n=== BUILD VERIFICATION SUMMARY ===")
        print(f"Schema Version : {DB_SCHEMA_VERSION}")
        print(f"Collections    : {db_cols}")
        print(f"Books          : {db_books}")
        print(f"Hadiths        : {db_hadiths} (expected {total_catalog})")
        print(f"FTS4 Entries   : {db_fts}")
        print(f"Raw DB Size    : {raw_size / (1024 * 1024):.2f} MB ({raw_size:,} bytes)")
        print(f"Gzip (.gz_dat) : {gz_size / (1024 * 1024):.2f} MB ({gz_size:,} bytes)")
        print(f"Compression    : {(1 - gz_size / raw_size) * 100:.1f}% smaller than raw DB")
        print(f"Output Path    : {output_gz_dat}")


def main() -> None:
    parser = argparse.ArgumentParser(description="Build compressed SQLite hadith database for Mishkat")
    parser.add_argument("--source-dir", type=Path, default=DEFAULT_SOURCE_DIR)
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    args = parser.parse_args()
    build_db(args.source_dir, args.output)


if __name__ == "__main__":
    main()
