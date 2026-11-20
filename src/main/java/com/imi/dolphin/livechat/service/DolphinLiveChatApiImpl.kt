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
import com.imi.dolphin.livechat.model.GeneratingStatusResponse
import com.imi.dolphin.livechat.model.GenerativeChatPatchRequest
import com.imi.dolphin.livechat.model.PanelHistoryResponse
import io.reactivex.rxjava3.core.Single
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.adapter.rxjava3.HttpException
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
        private const val TICKET_STATUS_CLOSED = "Closed"
        private const val CLOSED_TICKET_LOOKUP_COUNT = 20
    }

    private val contactIdCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val apiService: DolphinApiService =
        RetrofitClient(dolphinCore.channelUrl, dolphinCore.enableNetworkLogging, dolphinCore.networkLogger).instance.create(DolphinApiService::class.java)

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
        return Single.zip(sTicketList, getClosedTicketNumbers(token, accessToken, accountId)) { tickets, closed ->
            // /webchat/conversation tetap mengembalikan pesan tiket yang sudah di-close (tanpa penanda di pesannya),
            // jadi dibuang berdasarkan ticketStatus dari panel/history. Selama tiket belum di-close, chatnya tetap tampil.
            tickets.filter { it == null || it.ticketNumber == null || it.ticketNumber !in closed }
        }.let { convertSingleTicketListToSingleChatList(it, chatHistoryParser) }
    }

    private fun getClosedTicketNumbers(token: String, accessToken: String, accountId: String): Single<Set<String>> {
        return apiService.getPanelHistory(token, accessToken, accountId, CLOSED_TICKET_LOOKUP_COUNT)
            .map { response ->
                response.items
                    .filter { it.ticketStatus.equals(TICKET_STATUS_CLOSED, ignoreCase = true) }
                    .map { it.ticketNumber }
                    .toSet()
            }
            .onErrorResumeNext { error ->
                // 401 dibiarkan supaya ikut di-retry bersama request conversation; error lain tidak boleh
                // menyembunyikan chat aktif, jadi restore lanjut tanpa filter.
                if (error is HttpException && error.code() == 401) Single.error(error)
                else Single.just(emptySet())
            }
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
        transactionId: String, contactId: String, ticketNumber: String,
        sessionToken: String, accessToken: String, stoppedMessage: String?,
    ): Single<ResponseBody> {
        val partial = stoppedMessage?.takeIf { it.isNotEmpty() }
        return apiService.cancelGenerating(
            ticketId = transactionId,
            token = sessionToken,
            accessToken = accessToken,
            contactId = contactId,
            ticketNumber = ticketNumber,
            stoppedBeforeGenerate = if (partial == null) true else null,
            stoppedMessage = partial,
        )
    }

    override fun getGenerativeChatId(
        socialId: String, sessionToken: String, accessToken: String
    ): Single<String> {
        val contactIdSource: Single<String> = contactIdCache[socialId]?.let { Single.just(it) }
            ?: apiService.getContactIdBySocialId(
                token = sessionToken,
                accessToken = accessToken,
                socialId = socialId,
            ).map { responseBody ->
                responseBody.string().trim().removeSurrounding("\"")
            }.doOnSuccess { if (it.isNotEmpty()) contactIdCache[socialId] = it }

        return contactIdSource.flatMap { contactId ->
            if (contactId.isEmpty()) {
                Single.error(Exception("contactId kosong untuk socialId: $socialId"))
            } else {
                apiService.getGenerativeId(contactId)
            }
        }.map { responseBody ->
            val json = JSONObject(responseBody.string())
            if (json.isNull("chat_id")) "" else json.getString("chat_id")
        }
    }

    override fun sendGenerativeRating(
        generativeChatId: String, rating: String?, ratingFeedback: String?,
        sessionToken: String, accessToken: String
    ): Single<ResponseBody> {
        return apiService.postGenerativeRating(
            token = sessionToken,
            accessToken = accessToken,
            body = GenerativeChatPatchRequest(id = generativeChatId, rating = rating, ratingFeedback = ratingFeedback),
        )
    }

    override fun toggleFavoriteChat(
        generativeChatId: String, isFavorite: Boolean, sessionToken: String, accessToken: String,
    ): Single<ResponseBody> {
        return apiService.postGenerativeRating(
            token = sessionToken,
            accessToken = accessToken,
            body = GenerativeChatPatchRequest(id = generativeChatId, favorite = isFavorite),
        )
    }

    override fun getPanelHistory(
        sessionToken: String, accessToken: String, accountId: String, count: Int,
    ): Single<PanelHistoryResponse> {
        return apiService.getPanelHistory(sessionToken, accessToken, accountId, count)
    }

    override fun getTicketHistory(
        ticketNumber: String, accountId: String, sessionToken: String, accessToken: String,
        chatHistoryParser: ChatHistoryParser,
    ): Single<List<Chat?>> {
        val sTicketList = apiService.getTicketHistory(ticketNumber, accountId, sessionToken, accessToken)
        return convertSingleTicketListToSingleChatList(sTicketList, chatHistoryParser)
    }

    override fun getTicketNumber(sessionToken: String, accessToken: String): Single<String> {
        return apiService.getTicketNumber(sessionToken, accessToken).map { it.ticketNumber }
    }

    override fun deletePanelHistory(
        ticketNumber: String, accountId: String, sessionToken: String, accessToken: String,
    ): Single<ResponseBody> {
        return apiService.deletePanelHistory(sessionToken, accessToken, accountId, ticketNumber)
    }

    override fun getGeneratingStatus(ticketId: String, sessionToken: String, accessToken: String): Single<GeneratingStatusResponse> {
        return apiService.getGeneratingStatus(ticketId, sessionToken, accessToken)
    }

    override fun clearContact(contactId: String, sessionToken: String, accessToken: String): Single<ResponseBody> {
        contactIdCache.remove(contactId)
        return apiService.clearContact(sessionToken, accessToken, contactId)
    }

    override fun closeChat(
        contactId: String, sessionToken: String, accessToken: String, withoutReply: Boolean,
    ): Single<ResponseBody> {
        return apiService.closeChat(contactId, sessionToken, accessToken, withoutReply)
    }
}