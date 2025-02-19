package com.imi.dolphin.livechat.client

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.internal.http2.Header
import java.io.IOException

class HttpClient(private val url: String) {
    companion object {
        var GET = "GET";
        var POST = "POST"
        var MEDIA_TYPE_JSON = "application/json".toMediaType();
    }

    private val client: OkHttpClient = OkHttpClient()


    @Throws(IOException::class)
    fun get(endpoint: String, json: String? = null, bearerToken: String? = null): String? {
        val request = Request.Builder().apply {
            url(url + endpoint)
            method(GET, json?.toRequestBody(MEDIA_TYPE_JSON))


            // Add Bearer token if provided
            bearerToken?.let {
                header("Authorization", "Bearer $it")
            }


        }.build()

        println(request.toString())

        client.newCall(request).execute().use { response ->
            return handleHttpResponse(response)?.body?.string()
        }
    }

    @Throws(IOException::class)
    fun post(endpoint: String, json: String, bearerToken: String? = null): String? {
        val request = Request.Builder().apply {
            url(url + endpoint)
            method(POST, json.toRequestBody(MEDIA_TYPE_JSON))

            // Add Bearer token if provided
            bearerToken?.let {
                header("Authorization", "Bearer $it")
            }
        }.build()

        client.newCall(request).execute().use { response ->
            return handleHttpResponse(response)?.body?.string()
        }
    }

    @Throws(IOException::class)
    private fun handleHttpResponse(response: Response?): Response? {
        return if (response != null && response.isSuccessful) {
            response
        } else {
            handleHttpResponseError(response)
        }
    }

    @Throws(IOException::class)
    private fun handleHttpResponseError(response: Response?): Response? {
        if (response?.body == null) {
            throw IOException("Empty response body")
        } else {
            throw IOException("Unexpected response: ${response.code}, Body: ${response.toString()}")
        }
    }
}
