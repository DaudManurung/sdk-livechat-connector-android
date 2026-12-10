package com.imi.dolphin.livechat.client

import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.adapter.rxjava3.RxJava3CallAdapterFactory
import retrofit2.converter.gson.GsonConverterFactory

internal class RetrofitClient(
    httpUrl: String,
    enableLogging: Boolean = false,
    networkLogger: ((String) -> Unit)? = null,
    private val certificatePins: List<String> = emptyList(),
) {
    private val loggingInterceptor = HttpLoggingInterceptor(
        networkLogger?.let { cb -> HttpLoggingInterceptor.Logger { cb(it) } } ?: HttpLoggingInterceptor.Logger.DEFAULT
    ).apply {
        level = if (enableLogging) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.NONE
        redactHeader("Authorization")
        redactHeader("Cookie")
        redactHeader("Set-Cookie")
    }

    private val client by lazy {
        HttpClients.builder(httpUrl, certificatePins)
            .addInterceptor(loggingInterceptor)
            .build()
    }

    val instance: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(httpUrl)
            .addCallAdapterFactory(RxJava3CallAdapterFactory.create())
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
    }
}
