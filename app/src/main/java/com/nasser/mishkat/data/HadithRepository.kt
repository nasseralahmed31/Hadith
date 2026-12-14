package com.nasser.mishkat.data
import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
class HadithRepository(context:Context){ private val dao=MishkatDatabase.get(context).cacheDao(); private val gson=Gson(); suspend fun manifest()=Network.api.manifest(); suspend fun collection(id:String)=Network.api.collection(id); suspend fun page(path:String,forceNetwork:Boolean=false):List<Hadith>{ if(!forceNetwork) dao.get(path)?.let { val type=object:TypeToken<List<Hadith>>(){}.type; return gson.fromJson(it.json,type) }; val rows=Network.api.page(path); dao.put(CachedPage(path,gson.toJson(rows))); return rows }; suspend fun cachedPageCount()=dao.count() }
