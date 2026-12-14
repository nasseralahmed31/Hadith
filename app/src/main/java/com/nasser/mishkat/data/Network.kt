package com.nasser.mishkat.data
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
object Network { val api:HadithApi by lazy { Retrofit.Builder().baseUrl("https://nasseralahmed31.github.io/Hadith/data/").addConverterFactory(GsonConverterFactory.create()).build().create(HadithApi::class.java) } }
