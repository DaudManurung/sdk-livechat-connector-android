package com.imi.dolphin.livechat.client

import com.google.gson.JsonElement
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinTicket
import com.imi.dolphin.livechat.model.GenerativeChatPatchRequest
import com.imi.dolphin.livechat.model.GraphAuthRequest
import com.imi.dolphin.livechat.model.GraphAuthResponse
import io.reactivex.rxjava3.core.Single
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.Field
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

    @POST("/webchat/conversation")
    @FormUrlEncoded
    fun getConversation(
        @Field("token") token: String,
        @Field("access_token") accessToken: String,
        @Field("contactid") socialId: String,
        @Field("load_more_history") loadMoreHistory : Boolean,
        @Field("count") count : Int,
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

    // === Favorite Chat ===

    /**
     * POST /dolphin/apiv1/graph/auth — login khusus buat dapetin JWT yang dipakai
     * endpoint-endpoint di bawah /dolphin/apiv1/graph (favorite chat). Beda dari /oauth/token
     * biasa (yang ngasih UUID access_token buat endpoint-endpoint /webchat) — endpoint ini
     * nolak UUID token ("Invalid JWT format"), jadi wajib pakai token dari sini.
     *
     * TEST ONLY: request ini butuh username/password akun asli, bukan client credential.
     * Lihat komentar di DolphinLiveChatApiImpl soal kredensial hardcoded sementara.
     */
    @POST("/dolphin/apiv1/graph/auth")
    fun getGraphAuthToken(@Body body: GraphAuthRequest): Single<GraphAuthResponse>

    /**
     * GET /dolphin/apiv1/graph/generative/history — endpoint history generative umum,
     * `favorite` cuma filter (true = favorit doang, false = semua riwayat).
     * Prefix "/dolphin" & shape param dikonfirmasi dari curl widget web asli (dev-asfin):
     * cukup `sessionId` (session STOMP yang sudah ada begitu connect) — TIDAK butuh
     * generativeConfigId seperti asumsi awal SDK ini (parameter itu gak pernah dikirim
     * widget web sama sekali).
     */
    @GET("/dolphin/apiv1/graph/generative/history")
    fun getFavoriteChats(
        @Query("sessionId") sessionId: String,
        @Query("page") page: Int,
        @Query("size") size: Int = 10,
        @Query("favorite") favorite: Boolean = true,
        @Query("search") search: String? = null,
        @Query("chatHistoryLimit") chatHistoryLimit: Int = 25,
        @Query("isSingleChat") isSingleChat: Boolean = false,
        @Header("Authorization") auth: String,
    ): Single<ResponseBody>

    /**
     * PATCH /dolphin/apiv1/graph/generative/chat — satu endpoint yang dipakai untuk
     * BOTH toggle favorite DAN rating thumbs. Field null di body = tidak di-update.
     * Prefix "/dolphin" dikonfirmasi dari curl widget web asli (env dev-asfin).
     */
    @PATCH("/dolphin/apiv1/graph/generative/chat")
    fun patchGenerativeChat(
        @Body body: GenerativeChatPatchRequest,
        @Header("Authorization") auth: String,
        @Header("Content-Type") contentType: String = "application/json",
    ): Single<ResponseBody>

}