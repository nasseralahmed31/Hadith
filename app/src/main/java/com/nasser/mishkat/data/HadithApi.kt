package com.nasser.mishkat.data
import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Path
interface HadithApi {
 @GET("manifest.json") suspend fun manifest():DatasetManifest
 @GET("collections/{id}/index.json") suspend fun collection(@Path("id") id:String):CollectionIndex
 @GET("{path}") suspend fun pageRaw(@Path(value="path",encoded=true) path:String):ResponseBody
 @GET("collections/{id}/search-index.json") suspend fun searchIndex(@Path("id") id:String):SearchIndex
 @GET("narrators.json") suspend fun narrators():NarratorIndex
 @GET("adhkar.json") suspend fun adhkar():AdhkarData
}
data class DatasetManifest(val total_hadiths:Int=0,val collections:List<CollectionSummary> = emptyList(),val adhkar:AdhkarMeta?=null,val narrators:IndexMeta?=null)
data class IndexMeta(val path:String="",val total:Int=0,val sha256:String="")
data class AdhkarMeta(val path:String="",val total:Int=0,val chapters:Int=0,val sha256:String="")
data class CollectionSummary(val id:String,val name_ar:String,val hadith_count:Int,val book_count:Int)
data class CollectionIndex(val id:String,val name_ar:String,val hadith_count:Int,val books:List<BookIndex>)
data class BookIndex(val key:String,val name_ar:String,val hadith_count:Int,val pages:List<String>,val page_sizes:List<Int> = emptyList(),val page_sha256:List<String> = emptyList(),val chapters:List<ChapterIndex> = emptyList(),val size_bytes:Long=0)
data class ChapterIndex(val key:String,val name_ar:String,val hadith_count:Int,val pages:List<String>,val page_sha256:List<String> = emptyList(),val page_sizes:List<Int> = emptyList(),val size_bytes:Long=0)
data class Hadith(val id:String="",val hadith_number:String="",val reference:String="",val text_ar:String="",val isnad_ar:String="",val matn_ar:String="",val closing_ar:String="",val narrator:String="",val source_grade:String="",val grade_ar:String="",val source_reference:String="",val url_source:String="",val collection_id:String="",val collection_name_ar:String="",val book_key:String="",val book_name_ar:String="",val chapter_number:String="",val chapter_name_ar:String="",val has_variants:String="")
data class SearchIndex(val total:Int=0,val records:List<SearchRecord> = emptyList())
data class SearchRecord(val id:String="",val hadith_number:String="",val reference:String="",val text_ar:String="",val matn_ar:String="",val isnad_ar:String="",val narrator:String="",val grade_ar:String="",val source_grade:String="",val source_reference:String="",val url_source:String="",val book_key:String="",val book_name_ar:String="",val collection_id:String="",val collection_name_ar:String="",val chapter_number:String="",val chapter_name_ar:String="",val has_variants:String="")
data class NarratorIndex(val total:Int=0,val items:List<NarratorItem> = emptyList())
data class NarratorItem(val name:String="",val count:Int=0,val collections:List<String> = emptyList())
data class AdhkarData(val total:Int=0,val chapters:Int=0,val license:String="",val items:List<Dua> = emptyList())
data class Dua(val id:String="",val chapter_number:String="",val chapter_name_ar:String="",val dua_number:String="",val reference:String="",val text_ar:String="",val transliteration:String="",val translation:String="",val hisn_reference:String="")
