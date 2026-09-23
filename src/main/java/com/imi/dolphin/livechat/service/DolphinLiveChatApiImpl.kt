package com.imi.dolphin.livechat.service

import com.google.gson.JsonElement
import com.imi.dolphin.livechat.client.DolphinApiService
import com.imi.dolphin.livechat.client.RetrofitClient
import com.imi.dolphin.livechat.helper.AuthHelper
import com.imi.dolphin.livechat.helper.ChatHistoryParser
import com.imi.dolphin.livechat.helper.TimberHelper.logThis
import com.imi.dolphin.livechat.helper.getMimeType
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinTicket
import com.imi.dolphin.livechat.model.GenerativeChatPatchRequest
import com.imi.dolphin.livechat.model.GraphAuthRequest
import io.reactivex.rxjava3.core.Single
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import retrofit2.adapter.rxjava3.HttpException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.json.JSONObject
import java.io.File

internal class DolphinLiveChatApiImpl(
    private val dolphinCore: DolphinCore,
) : DolphinLiveChatApi {

    companion object {
        private const val USERNAME = "username"
        private const val PASSWORD = "password"
        private const val GRANT_TYPE = "grant_type"
        private const val REFRESH_TOKEN = "refresh_token"
        private const val BASIC = "Basic "
        private const val BEARER = "Bearer "
        private const val TOKEN = "token"
        private const val ACCESS_TOKEN = "access_token"
        private const val ACCOUNT_ID = "accountId"

        // Endpoint favorite chat (/apiv1/graph/*) selalu di host yang sama dengan channelUrl
        // tapi port-nya fixed 9443 — konfirmasi: response 404-nya dari Tomcat asli (bukan
        // gateway kosong) begitu path /apiv1/graph/generative/chat dipanggil di port ini,
        // beda dari /webchat/* (contact lookup, generative id, rating) yang TETAP di port
        // channelUrl biasa (apiService) — dua service ini gak di host/port yang sama.
        private const val GENERATIVE_API_PORT = 9443
    }

    // Cache in-memory, sengaja gak diexpire-check (testing only) — kalau expired, request
    // berikutnya bakal gagal 401 dan cache-nya di-reset biar fetch ulang.
    private var cachedGraphAuthToken: String? = null

    // Kredensial dari DolphinCore.generativeAuthUsername/Password (TEST ONLY, beda per
    // environment — lihat komentar di DolphinCore.kt), bukan di-hardcode di sini lagi.
    private fun getGraphAuthToken(): Single<String> {
        cachedGraphAuthToken?.let { return Single.just(it) }
        val username = dolphinCore.generativeAuthUsername
        val password = dolphinCore.generativeAuthPassword
        if (username.isNullOrEmpty() || password.isNullOrEmpty()) {
            return Single.error(Exception("generativeAuthUsername/Password belum di-set di DolphinCore"))
        }
        return generativeApiService.getGraphAuthToken(
            GraphAuthRequest(username = username, password = password)
        ).map { response ->
            response.token.also { cachedGraphAuthToken = it }
        }
    }

    private val apiService: DolphinApiService =
        RetrofitClient(dolphinCore.channelUrl).instance.create(DolphinApiService::class.java)

    // Retrofit client khusus /apiv1/graph/* (favorite chat) — service terpisah dari webchat
    // REST biasa, selalu di port 9443 di semua environment 3Dolphins.
    private val generativeApiService: DolphinApiService =
        RetrofitClient(buildGenerativeApiBaseUrl(dolphinCore.channelUrl)).instance.create(DolphinApiService::class.java)

    private fun buildGenerativeApiBaseUrl(channelUrl: String): String {
        val httpUrl = channelUrl.toHttpUrlOrNull() ?: return channelUrl
        return httpUrl.newBuilder().port(GENERATIVE_API_PORT).build().toString()
    }

    override fun getAccessToken(refreshToken: String?): Single<DolphinAccessToken> {
        val data = if (refreshToken != null) {
            mapOf(GRANT_TYPE to REFRESH_TOKEN, REFRESH_TOKEN to refreshToken)
        } else {
            mapOf(USERNAME to dolphinCore.clientId, GRANT_TYPE to PASSWORD, PASSWORD to dolphinCore.clientSecret)
        }
        val auth = BASIC + AuthHelper.generateBasicToken(dolphinCore)
        return apiService.getToken(data = data, auth = auth)
    }

    override fun getConversation(
        token: String, accountId: String, accessToken: String,
        loadMoreHistory: Boolean, count: Int, chatHistoryParser: ChatHistoryParser
    ): Single<List<Chat?>> {
        val sTicketList = apiService.getConversation(token, accessToken, accountId, loadMoreHistory, count)
        return convertSingleTicketListToSingleChatList(sTicketList, chatHistoryParser)
    }

    private fun convertSingleTicketListToSingleChatList(
        ticketList: Single<List<DolphinTicket?>>, chatHistoryParser: ChatHistoryParser
    ): Single<List<Chat?>> {
        return ticketList.map { tickets ->
            tickets.filterNotNull().let { chatHistoryParser.convertTicketListToChatList(it) }
        }
    }

    override fun getQueue(token: String, accessToken: String, accountId: String): Single<Int> {
        val data = mapOf(TOKEN to token, ACCESS_TOKEN to accessToken, ACCOUNT_ID to accountId)
        return apiService.getQueue(data).map { convertQueueJsonToQueue(it) }.onErrorReturn { 0 }
    }

    private fun convertQueueJsonToQueue(jsonElement: JsonElement): Int {
        return try {
            val responseStr = jsonElement.asJsonObject["response"].asString
            val response = JSONObject(responseStr)
            response.optInt("data", 0)
        } catch (e: Exception) {
            logThis().e(e)
            0
        }
    }

    override fun getUid(
        name: String, phoneNumber: String, email: String, customerId: String, generatedUid: String
    ): Single<String> {
        return apiService.getUid(name, phoneNumber, email, customerId, generatedUid)
            .map { responseBody -> responseBody.string() }
    }

    override fun sendFile(
        file: File, type: Chat.Type, sessionId: String, sessionToken: String, accessToken: String
    ): Single<ResponseBody> {
        val contentType = file.getMimeType()
        if (contentType.isNullOrEmpty()) throw Exception("content type can't be defined")
        val mediaType = contentType.toMediaType()
        val requestBody = file.asRequestBody(mediaType)
        val fileToUpload = MultipartBody.Part.createFormData("attachment", file.name, requestBody)
        return apiService.sendFile(
            auth = "$BEARER$accessToken",
            file = fileToUpload,
            sessionId = sessionId.toRequestBody(),
            token = sessionToken.toRequestBody(),
            accessToken = accessToken.toRequestBody()
        )
    }

    override fun cancelGenerating(
        transactionId: String, sessionId: String, sessionToken: String, accessToken: String
    ): Single<ResponseBody> {
        val data = mapOf(
            "transactionId" to transactionId,
            "sessionId" to sessionId,
            TOKEN to sessionToken,
            ACCESS_TOKEN to accessToken,
        )
        return apiService.cancelGenerating(data = data, auth = "$BEARER$accessToken")
    }

    override fun getGenerativeChatId(
        socialId: String, sessionToken: String, accessToken: String
    ): Single<String> {
        return apiService.getContactIdBySocialId(
            token = sessionToken,
            accessToken = accessToken,
            socialId = socialId,
        ).map { responseBody ->
            responseBody.string().trim().removeSurrounding("\"")
        }.flatMap { contactId ->
            if (contactId.isEmpty()) {
                Single.error(Exception("contactId kosong untuk socialId: $socialId"))
            } else {
                apiService.getGenerativeId(contactId)
            }
        }.map { responseBody ->
            val json = JSONObject(responseBody.string())
            json.getString("chat_id")
        }
    }

    // sessionToken/accessToken gak dipakai lagi di sini — rating & favorite sekarang satu
    // keluarga endpoint (/dolphin/apiv1/graph/generative/chat, auth JWT), jangan dicampur
    // sama /webchat/generative/rating (auth OAuth access_token) yang lama. Parameter tetap
    // dipertahankan biar signature ChatConnector/StompConnector di atasnya gak perlu berubah.
    override fun sendGenerativeRating(
        generativeChatId: String, rating: String?, ratingFeedback: String?,
        sessionToken: String, accessToken: String
    ): Single<ResponseBody> {
        return getGraphAuthToken().flatMap { token ->
            generativeApiService.patchGenerativeChat(
                body = GenerativeChatPatchRequest(id = generativeChatId, rating = rating, ratingFeedback = ratingFeedback),
                auth = "$BEARER$token",
            )
        }.doOnError(::clearGraphAuthTokenIfUnauthorized)
    }

    override fun getFavoriteChats(
        sessionId: String, page: Int, search: String?, favorite: Boolean, isSingleChat: Boolean,
    ): Single<ResponseBody> {
        return getGraphAuthToken().flatMap { token ->
            generativeApiService.getFavoriteChats(
                sessionId = sessionId,
                page = page,
                search = search,
                favorite = favorite,
                isSingleChat = isSingleChat,
                auth = "$BEARER$token",
            )
        }.doOnError(::clearGraphAuthTokenIfUnauthorized)
    }

    override fun toggleFavoriteChat(
        generativeChatId: String, isFavorite: Boolean, accessToken: String,
    ): Single<ResponseBody> {
        return getGraphAuthToken().flatMap { token ->
            generativeApiService.patchGenerativeChat(
                body = GenerativeChatPatchRequest(id = generativeChatId, favorite = isFavorite),
                auth = "$BEARER$token",
            )
        }.doOnError(::clearGraphAuthTokenIfUnauthorized)
    }

    /** JWT graph auth expired/invalid — buang cache biar request berikutnya login ulang. */
    private fun clearGraphAuthTokenIfUnauthorized(error: Throwable) {
        if (error is HttpException && error.code() == 401) {
            cachedGraphAuthToken = null
        }
    }
}