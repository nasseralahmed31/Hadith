package com.example.mishkat.data.remote

import com.example.mishkat.data.model.CollectionDetail
import com.example.mishkat.data.model.ExplanationResponse
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.model.ManifestResponse
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url

interface HadithRemoteApi {
    @GET
    suspend fun getManifest(@Url url: String): ManifestResponse

    @GET
    suspend fun getCollectionDetail(@Url url: String): CollectionDetail

    @GET
    suspend fun getHadiths(@Url url: String): List<Hadith>
}

interface HadeethEncRemoteApi {
    @GET("api/v1/hadeeths/one/")
    suspend fun getExplanation(
        @Query("language") language: String = "ar",
        @Query("id") id: String
    ): ExplanationResponse

    companion object {
        const val BASE_URL = "https://hadeethenc.com/"
        
        fun create(): HadeethEncRemoteApi {
            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(HadeethEncRemoteApi::class.java)
        }
    }
}

object HadithClient {
    val api: HadithRemoteApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://nasseralahmed31.github.io/Hadith/data/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(HadithRemoteApi::class.java)
    }
}
