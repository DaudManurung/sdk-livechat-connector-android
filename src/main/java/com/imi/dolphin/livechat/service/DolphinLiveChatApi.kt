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
     * Ambil list chat generative (favorite atau semua riwayat). Hasilnya berupa page (0-based).
     * Porting dari endpoint GET /dolphin/apiv1/graph/generative/history di web.
     */
    fun getFavoriteChats(
        sessionId: String,
        page: Int = 0,
        search: String? = null,
        favorite: Boolean = true,
        isSingleChat: Boolean = false,
    ): Single<ResponseBody>

    /**
     * Toggle favorite sebuah chat generative (add atau remove).
     * Pakai endpoint PATCH /apiv1/graph/generative/chat — endpoint yang sama dengan rating.
     * `isFavorite` = true untuk add, false untuk remove.
     */
    fun toggleFavoriteChat(
        generativeChatId: String,
        isFavorite: Boolean,
        accessToken: String,
    ): Single<ResponseBody>

}