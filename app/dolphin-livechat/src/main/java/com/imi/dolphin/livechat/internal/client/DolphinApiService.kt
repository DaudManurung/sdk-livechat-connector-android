package com.imi.dolphin.livechat.internal.client

import com.google.gson.JsonElement
import com.imi.dolphin.livechat.internal.chat.data.DolphinTicket
import com.imi.dolphin.livechat.internal.data.DolphinAccessToken
import io.reactivex.rxjava3.core.Single
import retrofit2.http.*

interface DolphinApiService {
    companion object {
        const val HEADER_ACCEPT_APPLICATION_JSON = "application/json"
    }

    @POST("/oauth/token")
    @FormUrlEncoded
    fun getToken(
        @FieldMap data: Map<String, String>,
        @Header("Authorization") auth: String,
        @Header("Accept") accept: String = HEADER_ACCEPT_APPLICATION_JSON
    ): Single<DolphinAccessToken>

    @GET("/webchat/conversation")
    fun getChatHistory(
        @Query("token") token: String,
        @Query("access_token") accessToken: String,
        @Query("contactid") socialId: String
    ): Single<List<DolphinTicket?>>

    @POST("/webchat/queue")
    @FormUrlEncoded
    fun getQueue(
        @FieldMap data: Map<String, String>,
        @Header("Accept") accept: String = HEADER_ACCEPT_APPLICATION_JSON
    ): Single<JsonElement>
}
