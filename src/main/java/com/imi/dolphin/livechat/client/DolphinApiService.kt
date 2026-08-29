package com.imi.dolphin.livechat.client

import com.google.gson.JsonElement
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinTicket
import io.reactivex.rxjava3.core.Single
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query

internal interface DolphinApiService {
    companion object {
        const val HEADER_ACCEPT_APPLICATION_JSON = "application/json"
    }

    @GET("/webchat/conversation")
    fun getConversation(
        @Query("token") token: String,
        @Query("access_token") accessToken: String,
        @Query("contactid") socialId: String,
        @Query("load_more_history") loadMoreHistory : Boolean,
        @Query("count") count : Int,
    ): Single<List<DolphinTicket?>>

    @POST("/webchat/queue")
    @FormUrlEncoded
    fun getQueue(
        @FieldMap data: Map<String, String>,
        @Header("Accept") accept: String = HEADER_ACCEPT_APPLICATION_JSON
    ): Single<JsonElement>

    @POST("/oauth/token")
    @FormUrlEncoded
    fun getToken(
        @FieldMap data: Map<String, String>,
        @Header("Authorization") auth: String,
        @Header("Accept") accept: String = HEADER_ACCEPT_APPLICATION_JSON
    ): Single<DolphinAccessToken>

    @GET("/uid")
    fun getUid(
        @Query("name") name: String,
        @Query("phone") phone: String,
        @Query("email") email: String,
        @Query("customerId") customerId : String?,
        @Query("generatedUID") generatedUid : String?,
    ): Single<ResponseBody>

    @Multipart
    @POST("/webchat/upload")
    fun sendFile(
        @Header("Authorization") auth: String?,
        @Part file: MultipartBody.Part?,
        @Part("sessionId") sessionId: RequestBody?,
        @Part("token") token: RequestBody?,
        @Part("access_token") accessToken: RequestBody?
    ): Single<ResponseBody>

    @POST("/webchat/generating/cancel")
    @FormUrlEncoded
    fun cancelGenerating(
        @FieldMap data: Map<String, String>,
        @Header("Authorization") auth: String,
        @Header("Accept") accept: String = HEADER_ACCEPT_APPLICATION_JSON
    ): Single<ResponseBody>

    // --- Document Library / Summary Document ---

    @POST("/webchat/summary/document")
    @FormUrlEncoded
    fun getSummaryDocumentList(
        @FieldMap data: Map<String, String>,
        @Header("Accept") accept: String = HEADER_ACCEPT_APPLICATION_JSON
    ): Single<ResponseBody>

    @Multipart
    @POST("/webchat/summary/document/upload")
    fun uploadSummaryDocument(
        @Header("Authorization") auth: String?,
        @Part file: MultipartBody.Part?,
        @Part("token") token: RequestBody?,
        @Part("access_token") accessToken: RequestBody?,
        @Part("contactid") contactId: RequestBody?,
    ): Single<ResponseBody>

    @POST("/webchat/summary/document/delete")
    @FormUrlEncoded
    fun deleteSummaryDocument(
        @FieldMap data: Map<String, String>,
        @Header("Accept") accept: String = HEADER_ACCEPT_APPLICATION_JSON
    ): Single<ResponseBody>

}