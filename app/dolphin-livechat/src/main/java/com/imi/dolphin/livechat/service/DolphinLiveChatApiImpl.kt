package com.imi.dolphin.livechat.service

import com.google.gson.JsonElement
import com.imi.dolphin.livechat.client.DolphinApiService
import com.imi.dolphin.livechat.client.RetrofitClient
import com.imi.dolphin.livechat.helper.AuthHelper
import com.imi.dolphin.livechat.helper.ChatHistoryParser
import com.imi.dolphin.livechat.helper.ChatHistoryParserImpl
import com.imi.dolphin.livechat.helper.TimberHelper.logThis
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinChat
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinTicket
import io.reactivex.rxjava3.core.Single
import org.json.JSONObject

internal class DolphinLiveChatApiImpl(
    private val dolphinCore: DolphinCore,
    private val dolphinAccessToken: DolphinAccessToken
) : DolphinLiveChatApi {

    companion object {
        private const val USERNAME = "username"
        private const val PASSWORD = "password"
        private const val GRANT_TYPE = "grant_type"
        private const val REFRESH_TOKEN = "refresh_token"
        private const val BASIC = "Basic "
        private const val TOKEN = "token"
        private const val ACCESS_TOKEN = "access_token"
        private const val ACCOUNT_ID = "accountId"
    }

    private val apiService: DolphinApiService =
        RetrofitClient(dolphinCore.channelUrl).instance.create(DolphinApiService::class.java)
    private val chatParser: ChatHistoryParser = ChatHistoryParserImpl(dolphinCore, dolphinAccessToken)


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
        token: String, accountId: String
    ): Single<List<DolphinChat?>> {
        val sTicketList =  apiService.getConversation(token, dolphinAccessToken.accessToken, accountId)

        return convertSingleTicketListToSingleChatList(sTicketList)
    }



    private fun convertSingleTicketListToSingleChatList(ticketList : Single<List<DolphinTicket?>>) : Single<List<DolphinChat?>> {
        return ticketList.map {
            ticket -> chatParser.convertTicketListToChatList(ticket)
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

}
