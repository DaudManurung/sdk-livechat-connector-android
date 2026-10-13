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

    /**
     * Ambil `chat_id` generative dari server, dibutuhkan sebagai `id` saat kirim rating.
     * Internally chain 2 API: idWithSocialId -> contactId, lalu generative/id -> chat_id
     * (persis alur di web bundle).
     */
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

    /**
     * Toggle favorite sebuah chat generative (add atau remove).
     * Pakai endpoint POST /webchat/generative/rating — endpoint yang sama dengan rating.
     * `isFavorite` = true untuk add, false untuk remove.
     */
    fun toggleFavoriteChat(
        generativeChatId: String,
        isFavorite: Boolean,
        sessionToken: String,
        accessToken: String,
    ): Single<ResponseBody>

    /**
     * Daftar ticket/sesi percakapan di panel history (level sesi, bukan per-pesan) — beda
     * dari [getConversation] (bubble aktif) dan [getTicketHistory] (pesan dalam 1 ticket).
     */
    fun getPanelHistory(
        sessionToken: String,
        accessToken: String,
        accountId: String,
        count: Int = 10,
    ): Single<PanelHistoryResponse>

    /** Detail pesan-pesan dalam satu ticket tertentu. */
    fun getTicketHistory(
        ticketNumber: String,
        accountId: String,
        sessionToken: String,
        accessToken: String,
        chatHistoryParser: ChatHistoryParser,
    ): Single<List<Chat?>>

    /** Ticket number aktif untuk session ini. */
    fun getTicketNumber(sessionToken: String, accessToken: String): Single<String>

    /** Hapus satu entri ticket dari panel history. */
    fun deletePanelHistory(
        ticketNumber: String,
        accountId: String,
        sessionToken: String,
        accessToken: String,
    ): Single<ResponseBody>

    /** Polling status generate AI (mis. GENERATED) berdasarkan ticketId. */
    fun getGeneratingStatus(ticketId: String, sessionToken: String, accessToken: String): Single<GeneratingStatusResponse>

    /** Reset conversation view kontak di server ("Chat Cleared") — dipanggil sebelum mulai chat baru. */
    fun clearContact(contactId: String, sessionToken: String, accessToken: String): Single<ResponseBody>

    /** Tutup ticket aktif — dipanggil sebelum mulai chat baru. */
    fun closeChat(
        contactId: String,
        sessionToken: String,
        accessToken: String,
        withoutReply: Boolean = true,
    ): Single<ResponseBody>

}