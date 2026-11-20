package com.imi.dolphin.livechat.service

import android.provider.ContactsContract.CommonDataKinds.Email
import com.imi.dolphin.livechat.helper.ChatHistoryParser
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.GeneratingStatusResponse
import com.imi.dolphin.livechat.model.PanelHistoryResponse
import io.reactivex.rxjava3.core.Single
import okhttp3.ResponseBody
import java.io.File

internal interface DolphinLiveChatApi {
    fun getAccessToken(refreshToken: String? = null): Single<DolphinAccessToken>

    /**
     * Pesan dari tiket yang belum di-close (kosong kalau tidak ada tiket terbuka).
     * panel/history dipakai untuk mencari tiket terbuka, isi pesannya dari tickethistory.
     */
    fun getActiveTicketChat(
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

    /** @param stoppedMessage teks jawaban yang sudah tampil; null/kosong = dihentikan sebelum ada teks. */
    fun cancelGenerating(
        transactionId: String,
        contactId: String,
        ticketNumber: String,
        sessionToken: String,
        accessToken: String,
        stoppedMessage: String?,
    ): Single<ResponseBody>

    fun getGenerativeChatId(
        socialId: String,
        sessionToken: String,
        accessToken: String
    ): Single<String>

    fun sendGenerativeRating(
        generativeChatId: String,
        rating: String?,
        ratingFeedback: String?,
        sessionToken: String,
        accessToken: String
    ): Single<ResponseBody>

    fun toggleFavoriteChat(
        generativeChatId: String,
        isFavorite: Boolean,
        sessionToken: String,
        accessToken: String,
    ): Single<ResponseBody>

    fun getPanelHistory(
        sessionToken: String,
        accessToken: String,
        accountId: String,
        count: Int = 10,
    ): Single<PanelHistoryResponse>

    fun getTicketHistory(
        ticketNumber: String,
        accountId: String,
        sessionToken: String,
        accessToken: String,
        chatHistoryParser: ChatHistoryParser,
    ): Single<List<Chat?>>

    fun getTicketNumber(sessionToken: String, accessToken: String): Single<String>

    fun deletePanelHistory(
        ticketNumber: String,
        accountId: String,
        sessionToken: String,
        accessToken: String,
    ): Single<ResponseBody>

    fun getGeneratingStatus(ticketId: String, sessionToken: String, accessToken: String): Single<GeneratingStatusResponse>

    fun clearContact(contactId: String, sessionToken: String, accessToken: String): Single<ResponseBody>

    fun closeChat(
        contactId: String,
        sessionToken: String,
        accessToken: String,
        withoutReply: Boolean = true,
    ): Single<ResponseBody>

}