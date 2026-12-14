package com.nasser.mishkat.data
import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.security.MessageDigest
class HadithRepository(context:Context) {
 private val dao=MishkatDatabase.get(context).cacheDao()
 private val gson=Gson()
 suspend fun manifest()=Network.api.manifest()
 suspend fun collection(id:String)=Network.api.collection(id)
 suspend fun searchIndex(id:String)=Network.api.searchIndex(id)
 suspend fun narrators()=Network.api.narrators()
 suspend fun adhkar()=Network.api.adhkar()
 suspend fun cachedPageCount()=dao.count()
 suspend fun cachedPages()=dao.all()
 suspend fun restorePages(pages:List<CachedPage>){pages.forEach{dao.put(it)}}
 suspend fun clearCache()=dao.clear()
 suspend fun page(path:String,expectedSha:String="",forceNetwork:Boolean=false):List<Hadith>{
  if(!forceNetwork) dao.get(path)?.let { cached ->
   if(expectedSha.isBlank()||cached.sha256==expectedSha) return gson.fromJson(cached.json,object:TypeToken<List<Hadith>>(){}.type)
  }
  val raw=Network.api.pageRaw(path).bytes()
  val digest=MessageDigest.getInstance("SHA-256").digest(raw).joinToString(""){"%02x".format(it)}
  if(expectedSha.isNotBlank()&&!digest.equals(expectedSha,true)) throw IllegalStateException("فشل التحقق من سلامة البيانات: "+path)
  val json=raw.toString(Charsets.UTF_8)
  val rows:List<Hadith> = gson.fromJson(json,object:TypeToken<List<Hadith>>(){}.type)
  dao.put(CachedPage(path,json,digest))
  return rows
 }
}
