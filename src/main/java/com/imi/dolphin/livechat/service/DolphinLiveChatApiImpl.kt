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
import com.imi.dolphin.livechat.model.SummaryDocument
import com.imi.dolphin.livechat.model.SummaryDocumentListResult
import io.reactivex.rxjava3.core.Single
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
    }

    private val apiService: DolphinApiService =
        RetrofitClient(dolphinCore.channelUrl).instance.create(DolphinApiService::class.java)


    override fun getAccessToken(refreshToken: String?): Single<DolphinAccessToken> {

        val data = if (refreshToken != null) {
            mapOf(
                GRANT_TYPE to REFRESH_TOKEN, REFRESH_TOKEN to refreshToken
            )
        } else {
            mapOf(
                USERNAME to dolphinCore.clientId,
                GRANT_TYPE to PASSWORD,
                PASSWORD to dolphinCore.clientSecret
            )
        }

        val auth = BASIC + AuthHelper.generateBasicToken(dolphinCore)

        return apiService.getToken(
            data = data,
            auth = auth,
        )
    }


    override fun getConversation(
        token: String,
        accountId: String,
        accessToken: String,
        loadMoreHistory: Boolean,
        count: Int,
        chatHistoryParser: ChatHistoryParser
    ): Single<List<Chat?>> {
        val sTicketList =
            apiService.getConversation(token, accessToken, accountId, loadMoreHistory, count);

        return convertSingleTicketListToSingleChatList(sTicketList, chatHistoryParser)
    }


    private fun convertSingleTicketListToSingleChatList(
        ticketList: Single<List<DolphinTicket?>>, chatHistoryParser: ChatHistoryParser
    ): Single<List<Chat?>> {
        return ticketList.map { tickets ->
            tickets.filterNotNull() // Remove null tickets
                .let { chatHistoryParser.convertTicketListToChatList(it) }
        }
    }


    override fun getQueue(token: String, accessToken: String, accountId: String): Single<Int> {
        val data = mapOf(
            TOKEN to token, ACCESS_TOKEN to accessToken, ACCOUNT_ID to accountId
        )

        return apiService.getQueue(data).map { convertQueueJsonToQueue(it) }
            .onErrorReturn { 0 } // Default to 0 in case of an error
    }

    private fun convertQueueJsonToQueue(jsonElement: JsonElement): Int {
        return try {
            val responseStr = jsonElement.asJsonObject["response"].asString
            val response = JSONObject(responseStr)
            response.optInt("data", 0)
        } catch (e: Exception) {
            logThis().e(e)
            0 // Return 0 in case of an error
        }
    }

    override fun getUid(
        name: String, phoneNumber: String, email: String, customerId: String, generatedUid: String
    ): Single<String> {
        return apiService.getUid(
            name, phoneNumber, email, customerId, generatedUid
        ).map { responseBody -> responseBody.string() }
    }

    override fun sendFile(
        file: File, type: Chat.Type, sessionId: String, sessionToken: String, accessToken: String
    ): Single<ResponseBody> {
        val contentType = file.getMimeType()

        if (contentType.isNullOrEmpty()) throw Exception("content type can't be defined")

        val mediaType = contentType.toMediaType()
        val requestBody = file.asRequestBody(mediaType)
        val fileToUpload = MultipartBody.Part.createFormData("attachment", file.name, requestBody)
        val sessionBody = sessionId.toRequestBody()
        val tokenBody = sessionToken.toRequestBody()
        val accessTokenBody = accessToken.toRequestBody()

        return apiService.sendFile(
            auth = "$BEARER$accessToken",
            file = fileToUpload,
            sessionId = sessionBody,
            token = tokenBody,
            accessToken = accessTokenBody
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

        return apiService.cancelGenerating(
            data = data,
            auth = "$BEARER$accessToken",
        )
    }

    // --- Document Library / Summary Document ---

    override fun getSummaryDocumentList(
        token: String,
        accessToken: String,
        contactId: String,
        page: Int,
        size: Int,
        showUserDocs: Boolean,
        search: String
    ): Single<SummaryDocumentListResult> {
        val data = mapOf(
            TOKEN to token,
            ACCESS_TOKEN to accessToken,
            "contactid" to contactId,
            "page" to page.toString(),
            "size" to size.toString(),
            "showUserDocs" to showUserDocs.toString(),
            "search" to search,
        )

        return apiService.getSummaryDocumentList(data)
            .map { responseBody -> convertResponseBodyToSummaryDocumentList(responseBody.string()) }
    }

    private fun convertResponseBodyToSummaryDocumentList(rawBody: String): SummaryDocumentListResult {
        return try {
            if (rawBody.isEmpty()) return SummaryDocumentListResult()

            val json = JSONObject(rawBody)
            val dataArray = json.optJSONArray("data") ?: return SummaryDocumentListResult()
            val totalResults = json.optInt("totalResults", 0)

            val documents = (0 until dataArray.length()).mapNotNull { index ->
                val item = dataArray.optJSONObject(index) ?: return@mapNotNull null
                SummaryDocument(
                    id = item.optString("id"),
                    title = item.optString("title"),
                    documentContentType = item.optString("documentContentType").takeIf { it.isNotEmpty() },
                    createdDate = item.optLong("createdDate", 0L),
                )
            }

            SummaryDocumentListResult(documents = documents, totalResults = totalResults)
        } catch (e: Exception) {
            logThis().e(e)
            SummaryDocumentListResult()
        }
    }

    override fun uploadSummaryDocument(
        file: File, token: String, accessToken: String, contactId: String
    ): Single<ResponseBody> {
        val contentType = file.getMimeType()

        if (contentType.isNullOrEmpty()) throw Exception("content type can't be defined")

        val mediaType = contentType.toMediaType()
        val requestBody = file.asRequestBody(mediaType)
        val fileToUpload = MultipartBody.Part.createFormData("attachment", file.name, requestBody)

        return apiService.uploadSummaryDocument(
            auth = "$BEARER$accessToken",
            file = fileToUpload,
            token = token.toRequestBody(),
            accessToken = accessToken.toRequestBody(),
            contactId = contactId.toRequestBody(),
        )
    }

    override fun deleteSummaryDocument(
        token: String, accessToken: String, contactId: String, documentId: String
    ): Single<ResponseBody> {
        val data = mapOf(
            TOKEN to token,
            ACCESS_TOKEN to accessToken,
            "contactid" to contactId,
            "documentid" to documentId,
        )

        return apiService.deleteSummaryDocument(data)
    }
}