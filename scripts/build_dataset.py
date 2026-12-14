#!/usr/bin/env python3
import csv,io,json,pathlib,urllib.request,zipfile,hashlib,datetime
URL="https://github.com/Jaguar16/open-hadith-data/releases/download/v1.1.0/collections-csv.zip"
SHA="f8b4a5bf97118447f7176a2bd2815867cf455894e3e8129c20801033a343cc2b"
OUT=pathlib.Path("public/data");SIZE=100
def read(z,n):
 with z.open(n) as f:return list(csv.DictReader(io.TextIOWrapper(f,encoding="utf-8-sig",newline="")))
def pick(r,*ks):
 for k in ks:
  if r.get(k) not in (None,""):return r[k]
 return ""
def write(p,x):
 p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(x,ensure_ascii=False,separators=(",",":")),encoding="utf-8")
def main():
 raw=urllib.request.urlopen(URL,timeout=120).read()
 if hashlib.sha256(raw).hexdigest()!=SHA:raise SystemExit("Dataset checksum mismatch")
 z=zipfile.ZipFile(io.BytesIO(raw));cs=read(z,"collections.csv");bs=read(z,"books.csv");chs=read(z,"chapters.csv");hs=read(z,"hadiths.csv");duas=read(z,"duas.csv")
 cmap={str(pick(x,"id","collection_id")):x for x in cs};bmap={}
 for b in bs:bmap.setdefault(str(pick(b,"collection_id","collection")),{})[str(pick(b,"book_number","number","id"))]=b
 chmap={}
 for c in chs:chmap.setdefault(str(pick(c,"collection_id","collection")) ,[]).append(c)
 fields=["id","hadith_id","collection_id","collection_key","book_number","book_key","chapter_number","hadith_number","reference","in_book_reference","text_ar","isnad_ar","matn_ar","closing_ar","narrator","source_grade","grade_ar","source_reference","url_source","has_variants"]
 groups={}
 seen_ids={}
 for h in hs:
  cid=str(pick(h,"collection_id"))
  if cid:
   bk=str(pick(h,"book_number","book_key") or "__unassigned")
   bucket=groups.setdefault(cid,{}).setdefault(bk,[])
   record={k:h.get(k,"") for k in fields if k in h}
   source_id=pick(h,"id","hadith_id")
   if not source_id:
    source_id=":".join(x for x in (bk,str(pick(h,"hadith_number")),str(pick(h,"reference","in_book_reference"))) if x)
   if not source_id:source_id=str(len(bucket)+1)
   identity=(cid,bk,str(source_id));seen_ids[identity]=seen_ids.get(identity,0)+1
   record["id"]=str(source_id)+(("#"+str(seen_ids[identity])) if seen_ids[identity]>1 else "")
   bucket.append(record)
 manifest={"schema_version":1,"source":"Jaguar16/open-hadith-data","source_release":"v1.1.0","generated_at":datetime.datetime.now(datetime.timezone.utc).isoformat(),"total_hadiths":len(hs),"collections":[]};narrators={}
 for cid,bgroups in groups.items():
  cm=cmap.get(cid,{});cname=pick(cm,"name_ar","title_ar","name","title") or "المصنف "+cid;books=[];total=0
  for bk,items in sorted(bgroups.items(),key=lambda x:(x[0]=="__unassigned",x[0])):
   bm=bmap.get(cid,{}).get(bk,{});bn=pick(bm,"name_ar","title_ar","name","title") or ("أحاديث غير مصنفة في كتاب" if bk=="__unassigned" else "الكتاب "+bk);pages=[];page_sizes=[];page_hashes=[]
   for start in range(0,len(items),SIZE):
    rel=f"collections/{cid}/pages/{bk}/{start//SIZE+1:04d}.json";write(OUT/rel,items[start:start+SIZE]);raw=(OUT/rel).read_bytes();pages.append(rel);page_sizes.append(len(raw));page_hashes.append(hashlib.sha256(raw).hexdigest())
   books.append({"key":bk,"name_ar":bn,"hadith_count":len(items),"pages":pages,"page_sizes":page_sizes,"page_sha256":page_hashes,"size_bytes":sum(page_sizes)});total+=len(items)
  chapters=[{k:v for k,v in c.items() if k in ("id","book_number","chapter_number","name_ar","title_ar","name","title")} for c in chmap.get(cid,[])]
  chapter_lookup={}
  for chapter in chapters:
   cb=str(pick(chapter,"book_number"));cn=str(pick(chapter,"chapter_number"))
   if cb and cn:chapter_lookup[(cb,cn)]=pick(chapter,"name_ar","title_ar","name","title") or ("الباب "+cn)
  for book in books:
   bk=str(book["key"]);items=bgroups.get(bk,[]);chapter_groups={}
   for item in items:
    cn=str(pick(item,"chapter_number"))
    if cn and (bk,cn) in chapter_lookup:chapter_groups.setdefault(cn,[]).append(item)
   book_chapters=[]
   for cn,chapter_items in sorted(chapter_groups.items(),key=lambda x:(not x[0].isdigit(),int(x[0]) if x[0].isdigit() else x[0])):
    rels=[];sizes=[];hashes=[]
    for offset in range(0,len(chapter_items),SIZE):
     rel=f"collections/{cid}/chapters/{bk}/{cn}/{offset//SIZE+1:04d}.json"
     write(OUT/rel,chapter_items[offset:offset+SIZE]);raw=(OUT/rel).read_bytes()
     rels.append(rel);sizes.append(len(raw));hashes.append(hashlib.sha256(raw).hexdigest())
    book_chapters.append({"key":cn,"name_ar":chapter_lookup[(bk,cn)],"hadith_count":len(chapter_items),"pages":rels,"page_sizes":sizes,"page_sha256":hashes,"size_bytes":sum(sizes)})
   book["chapters"]=book_chapters
  write(OUT/"collections"/cid/"index.json",{"id":cid,"name_ar":cname,"hadith_count":total,"books":books,"chapters":chapters})
  search_records=[]
  for bk,items in bgroups.items():
   bm=bmap.get(cid,{}).get(bk,{})
   book_name=pick(bm,"name_ar","title_ar","name","title") or ("أحاديث غير مصنفة في كتاب" if bk=="__unassigned" else "الكتاب "+bk)
   for offset,item in enumerate(items):
    narrator_name=pick(item,"narrator").strip()
    if narrator_name:narrators.setdefault(narrator_name,[]).append({"collection_id":cid,"collection_name_ar":cname,"book_name_ar":book_name,"hadith_id":str(pick(item,"id","hadith_id")),"hadith_number":pick(item,"hadith_number"),"reference":pick(item,"reference","in_book_reference")})
    search_records.append({"id":str(pick(item,"id","hadith_id")),"hadith_number":pick(item,"hadith_number"),"reference":pick(item,"reference","in_book_reference"),"text_ar":pick(item,"text_ar","matn_ar"),"matn_ar":pick(item,"matn_ar"),"isnad_ar":pick(item,"isnad_ar"),"narrator":pick(item,"narrator"),"grade_ar":pick(item,"grade_ar","source_grade"),"source_grade":pick(item,"source_grade"),"source_reference":pick(item,"source_reference"),"url_source":pick(item,"url_source"),"grade_en":pick(item,"grade_en"),"book_key":bk,"book_name_ar":book_name,"collection_id":cid,"collection_name_ar":cname,"book_number":bk,"chapter_number":pick(item,"chapter_number"),"chapter_name_ar":chapter_lookup.get((bk,str(pick(item,"chapter_number"))),""),"has_variants":pick(item,"has_variants")})
  write(OUT/"collections"/cid/"search-index.json",{"schema_version":1,"collection_id":cid,"collection_name_ar":cname,"total":len(search_records),"records":search_records})
  manifest["collections"].append({"id":cid,"name_ar":cname,"hadith_count":total,"book_count":len(books)})
 write(OUT/"narrators.json",{"schema_version":1,"total":len(narrators),"items":[{"name":name,"count":len(rows),"collections":sorted(set(x["collection_id"] for x in rows))} for name,rows in sorted(narrators.items(),key=lambda x:x[0])]})
 manifest["narrators"]={"path":"narrators.json","total":len(narrators),"sha256":hashlib.sha256((OUT/"narrators.json").read_bytes()).hexdigest(),"license":"CC0-1.0"}
 # Hisn al-Muslim: keep duas as a separate, independently browsable collection.
 hisn_chapters={str(pick(c,"chapter_number")):pick(c,"name_ar","title_ar","name","title") for c in chmap.get("hisn",[])}
 adhkar=[]
 for d in duas:
  if str(pick(d,"collection_id"))!="hisn":continue
  cn=str(pick(d,"chapter_number"))
  adhkar.append({"id":str(pick(d,"dua_number","id") or len(adhkar)+1),"chapter_number":cn,"chapter_name_ar":hisn_chapters.get(cn) or ("الباب "+cn),"dua_number":pick(d,"dua_number"),"reference":pick(d,"reference"),"text_ar":pick(d,"text_ar"),"transliteration":pick(d,"transliteration"),"translation":pick(d,"translation"),"context_en":pick(d,"context_en"),"hisn_reference":pick(d,"hisn_reference"),"url_source":pick(d,"url_source")})
 adhkar.sort(key=lambda x:(int(x["chapter_number"]) if str(x["chapter_number"]).isdigit() else 999999,int(x["dua_number"]) if str(x["dua_number"]).isdigit() else 999999))
 write(OUT/"adhkar.json",{"schema_version":1,"source":"Jaguar16/open-hadith-data@v1.1.0","license":"CC0-1.0","total":len(adhkar),"chapters":len(set(x["chapter_number"] for x in adhkar)),"items":adhkar})
 manifest["adhkar"]={"path":"adhkar.json","total":len(adhkar),"chapters":len(set(x["chapter_number"] for x in adhkar)),"size_bytes":(OUT/"adhkar.json").stat().st_size,"sha256":hashlib.sha256((OUT/"adhkar.json").read_bytes()).hexdigest(),"license":"CC0-1.0"}
 manifest["collections"].sort(key=lambda x:x["name_ar"]);write(OUT/"manifest.json",manifest)
 print(f"Built {len(hs)} hadiths across {len(manifest['collections'])} collections")
if __name__=="__main__":main()