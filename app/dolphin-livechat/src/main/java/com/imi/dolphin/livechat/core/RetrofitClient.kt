package com.imi.dolphin.livechat.core

import com.imi.dolphin.livechat.feature.auth.service.AuthClient
import okhttp3.*
import retrofit2.*
import retrofit2.converter.gson.GsonConverterFactory

class RetrofitClient(url: String) {
    private val retrofit: Retrofit = Retrofit.Builder().baseUrl(url)
        .addConverterFactory(GsonConverterFactory.create(GsonCore.gson))
        .client(OkHttpClient.Builder().build()).build()

    val authClient: AuthClient = retrofit.create(AuthClient::class.java);
}