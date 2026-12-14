#!/usr/bin/env python3
"""Build a cautious fuzzy Arabic-text map from source hadiths to HadeethEnc.

Matching is performed after Arabic orthographic normalization. A candidate is
published only when its similarity is high and clearly separated from runner-up.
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
from rapidfuzz import fuzz, process

BASE = "https://hadeethenc.com/api/v1"
DATA = pathlib.Path("public/data")
OUT = DATA / "explanations" / "hadeethenc-map.json"
UA = "MishkatHadithApp/1.1 (Arabic-hadith-reference-mapping)"
DIACRITICS = re.compile(r"[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
PUNCT = re.compile(r"[\s\u060C\u061B\u061F.,;:!?()\[\]{}«»\"'ـ…،؛]+")
TAG = re.compile(r"<[^>]*>")
MIN_LENGTH = 35
MIN_SCORE = 91.0
MIN_MARGIN = 5.0

def normalize(value):
    value = html.unescape(str(value or ""))
    value = TAG.sub(" ", value)
    value = DIACRITICS.sub("", value)
    value = value.translate(str.maketrans({
        "أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا",
        "ى": "ي", "ؤ": "و", "ئ": "ي",
    }))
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
        collection_id = str(index.get("id", index_path.parent.name))
        for book in index.get("books", []):
            for page in book.get("pages", []):
                rows = json.loads((DATA / page).read_text(encoding="utf-8"))
                for row in rows:
                    source_id = str(row.get("id") or row.get("hadith_id") or "")
                    if not source_id:
                        continue
                    variants = {}
                    for field in ("matn_ar", "text_ar"):
                        normalized = normalize(row.get(field))
                        if len(normalized) >= MIN_LENGTH:
                            variants[normalized] = field
                    if variants:
                        records.append({
                            "key": collection_id + ":" + source_id,
                            "collection_id": collection_id,
                            "variants": variants,
                        })
    return records

def hadeeth_ids():
    categories = get_json("/categories/list/?language=ar")
    ids = set()
    for category in categories:
        category_id = urllib.parse.quote(str(category["id"]), safe="")
        page = 1
        while True:
            result = get_json(f"/hadeeths/list/?language=ar&category_id={category_id}&page={page}&per_page=100")
            rows = result.get("data", []) if isinstance(result, dict) else []
            ids.update(str(row["id"]) for row in rows if row.get("id"))
            meta = result.get("meta", {}) if isinstance(result, dict) else {}
            last_page = int(meta.get("last_page") or page)
            if page >= last_page or not rows:
                break
            page += 1
    return sorted(ids, key=lambda x: (0, int(x)) if x.isdigit() else (1, x))

def detail(hadeeth_id):
    return get_json("/hadeeths/one/?" + urllib.parse.urlencode({"language": "ar", "id": hadeeth_id}))

def main():
    if not (DATA / "manifest.json").exists():
        raise SystemExit("Missing public/data/manifest.json; run build_dataset.py first")

    sources = source_records()
    ids = hadeeth_ids()
    failed = []
    hadeeth_texts = {}

    def fetch_one(hadeeth_id):
        data = detail(hadeeth_id)
        normalized = normalize(data.get("hadeeth"))
        return hadeeth_id, normalized

    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        futures = {pool.submit(fetch_one, hid): hid for hid in ids}
        for future in concurrent.futures.as_completed(futures):
            hid = futures[future]
            try:
                _, normalized = future.result()
                if len(normalized) >= MIN_LENGTH:
                    hadeeth_texts[hid] = normalized
            except Exception as exc:
                failed.append({"id": hid, "error": str(exc)[:180]})

    if failed:
        print(json.dumps({"api_failures": len(failed)}, ensure_ascii=False), file=sys.stderr)
        raise SystemExit(f"API detail retrieval failed for {len(failed)} IDs; refusing to publish an incomplete map.")

    choices = list(hadeeth_texts.items())
    choice_texts = [text for _, text in choices]
    choice_ids = [hid for hid, _ in choices]
    matches = {}
    ambiguous = []
    score_buckets = {"normalized_exact": 0, "high_confidence_fuzzy": 0}
    candidate_audit = []

    for source in sources:
        ranked = {}
        for variant, field in source["variants"].items():
            hits = process.extract(
                variant, choice_texts, scorer=fuzz.ratio, processor=None,
                limit=3, score_cutoff=MIN_SCORE
            )
            for _, score, index in hits:
                hid = choice_ids[index]
                previous = ranked.get(hid)
                if previous is None or score > previous["score"]:
                    ranked[hid] = {"score": round(float(score), 2), "field": field}

        ordered = sorted(ranked.items(), key=lambda item: item[1]["score"], reverse=True)
        if not ordered:
            continue

        best_id, best = ordered[0]
        second_score = ordered[1][1]["score"] if len(ordered) > 1 else 0.0
        margin = round(best["score"] - second_score, 2)
        if best["score"] >= MIN_SCORE and margin >= MIN_MARGIN:
            exact = best["score"] == 100.0
            matches[source["key"]] = {
                "id": best_id,
                "match": "normalized_exact" if exact else "fuzzy",
                "score": best["score"],
                "margin": margin,
                "source_field": best["field"],
                "verified": True
            }
            score_buckets["normalized_exact" if exact else "high_confidence_fuzzy"] += 1
        elif best["score"] >= MIN_SCORE:
            ambiguous.append({
                "source_key": source["key"],
                "best_score": best["score"],
                "runner_up_score": second_score,
                "margin": margin,
                "candidate_ids": [item[0] for item in ordered[:3]]
            })
        if best["score"] >= 80:
            candidate_audit.append({
                "source_key": source["key"],
                "candidates": [
                    {"id": hid, "score": info["score"], "field": info["field"]}
                    for hid, info in ordered[:3]
                ]
            })

    by_collection = {}
    for key in matches:
        collection_id = key.split(":", 1)[0]
        by_collection[collection_id] = by_collection.get(collection_id, 0) + 1

    stats = {
        "source_records_checked": len(sources),
        "hadeethenc_ids_checked": len(ids),
        "unique_matches": len(matches),
        "normalized_exact_matches": score_buckets["normalized_exact"],
        "high_confidence_fuzzy_matches": score_buckets["high_confidence_fuzzy"],
        "matched_by_collection": by_collection,
        "ambiguous_source_records": len(ambiguous),
        "api_failures": len(failed),
        "minimum_score": MIN_SCORE,
        "minimum_runner_up_margin": MIN_MARGIN
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    payload = {
        "schema_version": 2,
        "generated_at": datetime.datetime.now(datetime.timezone.utc).isoformat(),
        "source": "HadeethEnc API v1",
        "matching_method": "Arabic orthographic normalization + RapidFuzz character similarity; high-confidence unique winner only",
        "matches": matches,
        "stats": stats
    }
    OUT.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    report = {
        "stats": stats,
        "ambiguous": ambiguous,
        "candidate_audit_top_80": candidate_audit
    }
    (OUT.parent / "hadeethenc-map-report.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(json.dumps(stats, ensure_ascii=False))
    
if __name__ == "__main__":
    main()
