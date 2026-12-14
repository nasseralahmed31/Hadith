package com.nasser.mishkat.data
import retrofit2.http.GET
import retrofit2.http.Path
import okhttp3.ResponseBody
interface HadithApi {
 @GET("manifest.json") suspend fun manifest(): DatasetManifest
 @GET("collections/{id}/index.json") suspend fun collection(@Path("id") id: String): CollectionIndex
 @GET("{path}") suspend fun page(@Path(value="path", encoded=true) path: String): List<Hadith>
}
data class DatasetManifest(val total_hadiths:Int=0,val collections:List<CollectionSummary> = emptyList())
data class CollectionSummary(val id:String,val name_ar:String,val hadith_count:Int,val book_count:Int)
data class CollectionIndex(val id:String,val name_ar:String,val hadith_count:Int,val books:List<BookIndex>)
data class BookIndex(val key:String,val name_ar:String,val hadith_count:Int,val pages:List<String>,val page_sizes:List<Int> = emptyList(),val page_sha256:List<String> = emptyList())
data class Hadith(val id:String="",val hadith_number:String="",val reference:String="",val text_ar:String="",val isnad_ar:String="",val matn_ar:String="",val closing_ar:String="",val narrator:String="",val source_grade:String="",val grade_ar:String="",val source_reference:String="",val url_source:String="")
