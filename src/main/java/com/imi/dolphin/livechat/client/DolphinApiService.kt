package com.imi.dolphin.livechat.client

import com.google.gson.JsonElement
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinTicket
import com.imi.dolphin.livechat.model.GenerativeChatPatchRequest
import com.imi.dolphin.livechat.model.GenerativeRatingRequest
import io.reactivex.rxjava3.core.Single
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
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

    // === Generative Rating ===

    @GET("/webchat/contact/idWithSocialId")
    fun getContactIdBySocialId(
        @Query("token") token: String,
        @Query("access_token") accessToken: String,
        @Query("socialId") socialId: String,
        @Query("socialIdField") socialIdField: String = "social_id_wc",
    ): Single<ResponseBody>

    @GET("/webchat/generative/id")
    fun getGenerativeId(
        @Query("contactId") contactId: String,
    ): Single<ResponseBody>

    @POST("/webchat/generative/rating")
    fun sendGenerativeRating(
        @Query("token") token: String,
        @Query("access_token") accessToken: String,
        @Body body: GenerativeRatingRequest,
    ): Single<ResponseBody>

    // === Favorite Chat ===

    /**
     * GET /apiv1/graph/generative/history dengan param favorite=true.
     * Sama persis dengan endpoint history biasa, cuma tambah filter favorite.
     */
    @GET("/apiv1/graph/generative/history")
    fun getFavoriteChats(
        @Query("sessionId") sessionId: String,
        @Query("generativeConfigId") generativeConfigId: String,
        @Query("page") page: Int,
        @Query("size") size: Int = 5,
        @Query("favorite") favorite: Boolean = true,
        @Query("search") search: String? = null,
        @Query("chatHistoryLimit") chatHistoryLimit: Int = 50,
        @Query("isSingleChat") isSingleChat: Boolean = true,
    ): Single<ResponseBody>

    /**
     * PATCH /apiv1/graph/generative/chat — satu endpoint yang dipakai untuk
     * BOTH toggle favorite DAN rating thumbs. Field null di body = tidak di-update.
     */
    @PATCH("/apiv1/graph/generative/chat")
    fun patchGenerativeChat(
        @Body body: GenerativeChatPatchRequest,
        @Header("Authorization") auth: String,
        @Header("Content-Type") contentType: String = "application/json",
    ): Single<ResponseBody>

}