#!/usr/bin/env python3
import json
import sqlite3
from pathlib import Path

DATA = Path("app/src/main/assets/data")
OUT = Path("mishkat_47159.db")

manifest = json.loads((DATA / "manifest.json").read_text(encoding="utf-8"))
expected = int(manifest["total_hadiths"])

if OUT.exists():
    OUT.unlink()

db = sqlite3.connect(OUT)
db.execute("PRAGMA journal_mode=DELETE")
db.execute("PRAGMA synchronous=FULL")
db.executescript("""
CREATE TABLE collections (
  id TEXT PRIMARY KEY,
  name_ar TEXT NOT NULL,
  hadith_count INTEGER NOT NULL,
  book_count INTEGER NOT NULL,
  source_json TEXT NOT NULL
);
CREATE TABLE books (
  collection_id TEXT NOT NULL,
  book_key TEXT NOT NULL,
  name_ar TEXT NOT NULL,
  hadith_count INTEGER NOT NULL,
  source_json TEXT NOT NULL,
  PRIMARY KEY(collection_id, book_key),
  FOREIGN KEY(collection_id) REFERENCES collections(id)
);
CREATE TABLE hadiths (
  row_id INTEGER PRIMARY KEY AUTOINCREMENT,
  uid TEXT NOT NULL UNIQUE,
  collection_id TEXT NOT NULL,
  collection_name_ar TEXT,
  id TEXT,
  hadith_number TEXT,
  reference TEXT,
  in_book_reference TEXT,
  book_number TEXT,
  book_key TEXT,
  book_name_ar TEXT,
  chapter_number TEXT,
  chapter_name_ar TEXT,
  text_ar TEXT,
  isnad_ar TEXT,
  matn_ar TEXT,
  closing_ar TEXT,
  narrator TEXT,
  grade_ar TEXT,
  source_grade TEXT,
  source_reference TEXT,
  url_source TEXT,
  has_variants TEXT,
  source_json TEXT NOT NULL,
  FOREIGN KEY(collection_id) REFERENCES collections(id)
);
CREATE INDEX idx_hadith_collection_number ON hadiths(collection_id, hadith_number);
CREATE INDEX idx_hadith_reference ON hadiths(reference);
CREATE INDEX idx_hadith_book ON hadiths(collection_id, book_key);
""")

total = 0
seen_pages = set()

try:
    with db:
        for c in manifest["collections"]:
            cid = c["id"]
            index_path = DATA / "collections" / cid / "index.json"
            index = json.loads(index_path.read_text(encoding="utf-8"))
            db.execute(
                "INSERT INTO collections VALUES(?,?,?,?,?)",
                (cid, c["name_ar"], int(c["hadith_count"]), int(c["book_count"]),
                 json.dumps(c, ensure_ascii=False))
            )

            for book in index.get("books", []):
                bkey = str(book.get("key", ""))
                db.execute(
                    "INSERT INTO books VALUES(?,?,?,?,?)",
                    (cid, bkey, book.get("name_ar", ""), int(book.get("hadith_count", 0)),
                     json.dumps(book, ensure_ascii=False))
                )
                for rel in book.get("pages", []):
                    if rel in seen_pages:
                        continue
                    seen_pages.add(rel)
                    page_path = DATA / rel
                    rows = json.loads(page_path.read_text(encoding="utf-8"))
                    if not isinstance(rows, list):
                        raise RuntimeError(f"Expected a list in {page_path}")
                    for h in rows:
                        uid = str(h.get("uid") or f"{cid}:{bkey}:{h.get('hadith_number','')}:{total}")
                        values = (
                            uid, cid, c["name_ar"], h.get("id"), h.get("hadith_number"),
                            h.get("reference"), h.get("in_book_reference"),
                            h.get("book_number", bkey), bkey,
                            h.get("book_name_ar", book.get("name_ar")),
                            h.get("chapter_number"), h.get("chapter_name_ar"),
                            h.get("text_ar"), h.get("isnad_ar"), h.get("matn_ar"),
                            h.get("closing_ar"), h.get("narrator"), h.get("grade_ar"),
                            h.get("source_grade"), h.get("source_reference"),
                            h.get("url_source"), h.get("has_variants"),
                            json.dumps(h, ensure_ascii=False, separators=(",", ":"))
                        )
                        db.execute("""
                          INSERT INTO hadiths (
                            uid, collection_id, collection_name_ar, id, hadith_number,
                            reference, in_book_reference, book_number, book_key, book_name_ar,
                            chapter_number, chapter_name_ar, text_ar, isnad_ar, matn_ar,
                            closing_ar, narrator, grade_ar, source_grade, source_reference,
                            url_source, has_variants, source_json
                          ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                        """, values)
                        total += 1

    actual = db.execute("SELECT COUNT(*) FROM hadiths").fetchone()[0]
    if actual != expected:
        raise RuntimeError(f"Count mismatch: expected {expected}, exported {actual}")
    integrity = db.execute("PRAGMA integrity_check").fetchone()[0]
    if integrity != "ok":
        raise RuntimeError(f"SQLite integrity check failed: {integrity}")
    db.execute("VACUUM")
finally:
    db.close()

print(f"Created {OUT} with {total} hadiths from {len(manifest['collections'])} collections.")
