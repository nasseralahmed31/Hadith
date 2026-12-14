#!/usr/bin/env python3
"""Build a conservative exact-text map from Mishkat records to HadeethEnc IDs.

Only unique normalized Arabic text matches are published. No fuzzy matching and
no explanation text is copied; the app retrieves details from HadeethEnc itself.
"""
import concurrent.futures
import datetime
import html
import json
import pathlib
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = "https://hadeethenc.com/api/v1"
DATA = pathlib.Path("public/data")
OUT = DATA / "explanations" / "hadeethenc-map.json"
UA = "MishkatHadithApp/1.0 (exact-reference-mapping)"
DIACRITICS = re.compile(r"[\u064B-\u065F\u0670\u0640]")
PUNCT = re.compile(r"[\s\u060C\u061B\u061F.,;:!?()\[\]{}«»\"'ـ]+")
TAG = re.compile(r"<[^>]*>")

def normalize(value):
    value = html.unescape(str(value or ""))
    value = TAG.sub(" ", value)
    value = DIACRITICS.sub("", value)
    return PUNCT.sub("", value)

def get_json(path, attempts=5):
    url = BASE + path
    for attempt in range(attempts):
        req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
        try:
            with urllib.request.urlopen(req, timeout=30) as response:
                return json.load(response)
        except urllib.error.HTTPError as exc:
            if exc.code not in (429, 500, 502, 503, 504) or attempt == attempts - 1:
                raise
            time.sleep(min(2 ** attempt, 20))
        except (urllib.error.URLError, TimeoutError):
            if attempt == attempts - 1:
                raise
            time.sleep(min(2 ** attempt, 20))
    raise RuntimeError("API request retries exhausted")

def source_records():
    records = []
    for index_path in sorted((DATA / "collections").glob("*/index.json")):
        index = json.loads(index_path.read_text(encoding="utf-8"))
        cid = str(index.get("id", index_path.parent.name))
        for book in index.get("books", []):
            for page in book.get("pages", []):
                page_path = DATA / page
                rows = json.loads(page_path.read_text(encoding="utf-8"))
                for row in rows:
                    sid = str(row.get("id") or row.get("hadith_id") or "")
                    if not sid:
                        continue
                    candidates = set()
                    for field in ("text_ar", "matn_ar"):
                        value = normalize(row.get(field))
                        if len(value) >= 30:
                            candidates.add(value)
                    for value in candidates:
                        records.append((cid + ":" + sid, value))
    return records

def hadeeth_ids():
    categories = get_json("/categories/list/?language=ar")
    ids = set()
    for category in categories:
        cid = urllib.parse.quote(str(category["id"]), safe="")
        page = 1
        while True:
            result = get_json(f"/hadeeths/list/?language=ar&category_id={cid}&page={page}&per_page=100")
            rows = result.get("data", []) if isinstance(result, dict) else []
            ids.update(str(row["id"]) for row in rows if row.get("id"))
            meta = result.get("meta", {}) if isinstance(result, dict) else {}
            last = int(meta.get("last_page") or page)
            if page >= last or not rows:
                break
            page += 1
    return sorted(ids, key=lambda x: (0, int(x)) if x.isdigit() else (1, x))

def detail(hid):
    return get_json("/hadeeths/one/?" + urllib.parse.urlencode({"language": "ar", "id": hid}))

def main():
    if not (DATA / "manifest.json").exists():
        raise SystemExit("Missing public/data/manifest.json; run build_dataset.py first")
    source = source_records()
    reverse = {}
    for key, text in source:
        reverse.setdefault(text, set()).add(key)
    ids = hadeeth_ids()
    exact_matches = {}
    ambiguous = 0
    failed = []
    def consume(hid):
        data = detail(hid)
        text = normalize(data.get("hadeeth"))
        return hid, text
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        futures = {pool.submit(consume, hid): hid for hid in ids}
        for future in concurrent.futures.as_completed(futures):
            hid = futures[future]
            try:
                _, text = future.result()
                if not text:
                    continue
                source_keys = reverse.get(text, set())
                for key in source_keys:
                    exact_matches.setdefault(key, set()).add(hid)
            except Exception as exc:
                failed.append({"id": hid, "error": str(exc)[:180]})
    matches = {}
    matched_by_collection = {}
    for key, found in exact_matches.items():
        if len(found) == 1:
            matches[key] = {"id": next(iter(found)), "match": "exact", "verified": True}
            collection_id = key.split(":", 1)[0]
            matched_by_collection[collection_id] = matched_by_collection.get(collection_id, 0) + 1
        else:
            ambiguous += 1
    OUT.parent.mkdir(parents=True, exist_ok=True)
    payload = {
        "schema_version": 1,
        "generated_at": datetime.datetime.now(datetime.timezone.utc).isoformat(),
        "source": "HadeethEnc API v1",
        "matching_method": "exact Arabic text after removing diacritics, tatweel, punctuation and whitespace",
        "matches": matches,
        "stats": {
            "source_records_checked": len({key for key, _ in source}),
            "hadeethenc_ids_checked": len(ids),
            "unique_exact_matches": len(matches),
            "matched_by_collection": matched_by_collection,
            "ambiguous_source_records": ambiguous,
            "api_failures": len(failed)
        }
    }
    OUT.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    (OUT.parent / "hadeethenc-map-report.json").write_text(
        json.dumps({"stats": payload["stats"], "failures": failed}, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8"
    )
    print(json.dumps(payload["stats"], ensure_ascii=False))
    if failed:
        print(f"ERROR: {len(failed)} HadeethEnc detail requests failed; refusing to publish a partial map. Rerun the workflow.", file=sys.stderr)
        raise SystemExit(2)

if __name__ == "__main__":
    main()
