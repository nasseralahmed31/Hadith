package com.example.mishkat.data.remote

import com.example.mishkat.data.model.CollectionDetail
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.model.ManifestResponse
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

interface HadithRemoteApi {
    suspend fun getManifest(url: String): ManifestResponse
    suspend fun getCollectionDetail(url: String): CollectionDetail
    suspend fun getHadiths(url: String): List<Hadith>
}

/**
 * Lightweight zero-dependency remote fallback using standard `HttpURLConnection` + `Gson`.
 * Replaces Retrofit + OkHttp since primary data is 100% bundled locally in SQLite.
 */
object HadithClient {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000
    private val gson = Gson()

    val api: HadithRemoteApi = object : HadithRemoteApi {
        override suspend fun getManifest(url: String): ManifestResponse = withContext(Dispatchers.IO) {
            val json = fetchText(url)
            gson.fromJson(json, ManifestResponse::class.java)
                ?: throw IllegalStateException("Empty manifest response")
        }

        override suspend fun getCollectionDetail(url: String): CollectionDetail = withContext(Dispatchers.IO) {
            val json = fetchText(url)
            gson.fromJson(json, CollectionDetail::class.java)
                ?: throw IllegalStateException("Empty collection detail response")
        }

        override suspend fun getHadiths(url: String): List<Hadith> = withContext(Dispatchers.IO) {
            val json = fetchText(url)
            val type = object : TypeToken<List<Hadith>>() {}.type
            gson.fromJson<List<Hadith>>(json, type) ?: emptyList()
        }
    }

    private fun fetchText(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code for $urlString")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
