package com.imi.dolphin.livechat.client

import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Pabrik OkHttpClient bersama untuk REST dan WebSocket, supaya kebijakan keamanannya satu. */
internal object HttpClients {

    fun builder(channelUrl: String, certificatePins: List<String>): OkHttpClient.Builder {
        val builder = OkHttpClient.Builder()
        if (certificatePins.isNotEmpty()) {
            val host = channelUrl.toHttpUrl().host
            builder.certificatePinner(
                CertificatePinner.Builder().add(host, *certificatePins.toTypedArray()).build()
            )
        }
        return builder
    }
}
