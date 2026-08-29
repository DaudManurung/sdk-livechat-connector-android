package com.imi.dolphin.livechat.service

import android.provider.ContactsContract.CommonDataKinds.Email
import com.imi.dolphin.livechat.helper.ChatHistoryParser
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.SummaryDocumentListResult
import io.reactivex.rxjava3.core.Single
import okhttp3.ResponseBody
import java.io.File

internal interface DolphinLiveChatApi {
    fun getAccessToken(refreshToken: String? = null): Single<DolphinAccessToken>

    fun getConversation(
        token: String,
        accountId: String,
        accessToken: String,
        loadMoreHistory : Boolean = true,
        count : Int = 10,
        chatHistoryParser: ChatHistoryParser
    ): Single<List<Chat?>>

    fun getQueue(token: String, accessToken: String, accountId: String): Single<Int>

    fun getUid(
        name: String,
        phoneNumber: String,
        email: String,
        customerId: String = "",
        generatedUid: String = ""
    ): Single<String>

    fun sendFile(
        file: File,
        type: Chat.Type,
        sessionId: String,
        sessionToken: String,
        accessToken: String
    ): Single<ResponseBody>

    fun cancelGenerating(
        transactionId: String,
        sessionId: String,
        sessionToken: String,
        accessToken: String
    ): Single<ResponseBody>

    // --- Document Library / Summary Document ---

    fun getSummaryDocumentList(
        token: String,
        accessToken: String,
        contactId: String,
        page: Int,
        size: Int,
        showUserDocs: Boolean,
        search: String
    ): Single<SummaryDocumentListResult>

    fun uploadSummaryDocument(
        file: File,
        token: String,
        accessToken: String,
        contactId: String
    ): Single<ResponseBody>

    fun deleteSummaryDocument(
        token: String,
        accessToken: String,
        contactId: String,
        documentId: String
    ): Single<ResponseBody>

}