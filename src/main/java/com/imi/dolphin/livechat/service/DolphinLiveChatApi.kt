package com.imi.dolphin.livechat.service

import android.provider.ContactsContract.CommonDataKinds.Email
import com.imi.dolphin.livechat.helper.ChatHistoryParser
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.Chat
import io.reactivex.rxjava3.core.Single
import okhttp3.ResponseBody
import java.io.File

internal interface DolphinLiveChatApi {
    fun getAccessToken(refreshToken: String? = null): Single<DolphinAccessToken>

    fun getConversation(
        token: String,
        accountId: String,
        accessToken: String,
        chatHistoryParser: ChatHistoryParser
    ): Single<List<Chat?>>

    fun getQueue(token: String, accessToken: String, accountId: String): Single<Int>

    fun getUid(
        name: String,
        phoneNumber: String,
        email: String,
        customerId: String? = null,
        generatedUid: String? = null
    ): Single<String>

    fun sendFile(
        file: File,
        type: Chat.Type,
        sessionId: String,
        sessionToken: String,
        accessToken: String
    ): Single<ResponseBody>

}