package com.imi.dolphin.livechat.client

import com.google.gson.JsonElement
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinTicket
import com.imi.dolphin.livechat.model.GeneratingStatusResponse
import com.imi.dolphin.livechat.model.GenerativeChatPatchRequest
import com.imi.dolphin.livechat.model.PanelHistoryResponse
import com.imi.dolphin.livechat.model.TicketNumberResponse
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

    /**
     * POST /webchat/generative/rating — satu endpoint yang dipakai untuk BOTH toggle
     * favorite DAN rating thumbs pesan generative. Field null di body = tidak di-update.
     * Pakai access_token OAuth biasa (bukan JWT terpisah) — dikonfirmasi dari curl widget
     * web asli di environment beta.
     */
    @POST("/webchat/generative/rating")
    fun postGenerativeRating(
        @Query("token") token: String,
        @Query("access_token") accessToken: String,
        @Body body: GenerativeChatPatchRequest,
    ): Single<ResponseBody>

    // === Panel History, Ticket History & Generating Status ===
    // Dikonfirmasi dari curl widget web asli di environment beta.

    /**
     * POST /webchat/panel/history — daftar ticket/sesi percakapan di panel history (beda dari
     * /webchat/conversation yang isinya bubble chat sesi aktif, dan beda dari /webchat/tickethistory
     * yang isinya pesan-pesan DALAM satu ticket). Response: `{retentionDays, hasMore, items: [...]}`.
     */
    @POST("/webchat/panel/history")
    @FormUrlEncoded
    fun getPanelHistory(
        @Field("token") token: String,
        @Field("access_token") accessToken: String,
        @Field("contactid") socialId: String,
        @Field("count") count: Int = 10,
    ): Single<PanelHistoryResponse>

    /** POST /webchat/panel/history/delete — hapus satu entri ticket dari panel history. */
    @POST("/webchat/panel/history/delete")
    @FormUrlEncoded
    fun deletePanelHistory(
        @Field("token") token: String,
        @Field("access_token") accessToken: String,
        @Field("contactid") socialId: String,
        @Field("ticketNumber") ticketNumber: String,
    ): Single<ResponseBody>

    /**
     * POST /webchat/tickethistory — detail pesan-pesan dalam satu ticket tertentu. Shape
     * response-nya sama persis dengan /webchat/conversation (list [DolphinTicket]).
     */
    @POST("/webchat/tickethistory")
    @FormUrlEncoded
    fun getTicketHistory(
        @Field("ticket_number") ticketNumber: String,
        @Field("contactid") socialId: String,
        @Field("token") token: String,
        @Field("access_token") accessToken: String,
    ): Single<List<DolphinTicket?>>

    /**
     * POST /ticketNumber — ambil ticket number aktif untuk session ini. Beda dari endpoint
     * lain, path ini TIDAK diprefix "/webchat".
     */
    @POST("/ticketNumber")
    @FormUrlEncoded
    fun getTicketNumber(
        @Field("token") token: String,
        @Field("access_token") accessToken: String,
    ): Single<TicketNumberResponse>

    /**
     * GET /webchat/generating/status — polling status generate AI (mis. GENERATED) berdasarkan
     * ticketId. Server balik 415 tanpa header Content-Type ini walau request-nya GET tanpa body.
     */
    @GET("/webchat/generating/status")
    fun getGeneratingStatus(
        @Query("ticketId") ticketId: String,
        @Query("token") token: String,
        @Query("access_token") accessToken: String,
        @Header("Content-Type") contentType: String = "application/json; chatset=utf-8",
    ): Single<GeneratingStatusResponse>

    // === New Chat ===
    // Dipanggil sebelum mulai chat baru (tombol "+" widget web) — tutup ticket lama di server.
    // POST tanpa body (Content-Length: 0).

    /** POST /webchat/close — tutup ticket aktif. `withoutReply=true` = tutup tanpa perlu balasan. */
    @POST("/webchat/close")
    fun closeChat(
        @Query("contactId") contactId: String,
        @Query("token") token: String,
        @Query("access_token") accessToken: String,
        @Query("withoutReply") withoutReply: Boolean = true,
    ): Single<ResponseBody>

}