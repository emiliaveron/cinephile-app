package com.example.cinephileproject.di

import android.content.Context
import com.example.cinephileproject.data.remote.TmdbApi
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object NetworkModule {
    private const val BASE_URL = "https://api.themoviedb.org/3/"

    fun tmdbClient(context: Context, apiKey: String, enableLogs: Boolean = true): TmdbApi {
        val authInterceptor = Interceptor { chain ->
            val newUrl = chain.request().url.newBuilder()
                .addQueryParameter("api_key", apiKey)
                .build()
            val req = chain.request().newBuilder().url(newUrl).build()
            chain.proceed(req)
        }

        val logging = HttpLoggingInterceptor().apply {
            level = if (enableLogs) HttpLoggingInterceptor.Level.BASIC
            else HttpLoggingInterceptor.Level.NONE
        }

        val ok = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(ok)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbApi::class.java)
    }
}
