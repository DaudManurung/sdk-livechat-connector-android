package com.imi.dolphin.livechat.model

/**
 * Satu entri chat yang di-favorite user. Dipakai di [FavoriteChatListEvent].
 *
 * `id` = chat_id generative (bukan transactionId), dipakai buat toggle favorite lewat
 * [ChatConnector.toggleFavoriteChat]. `conversationId` bisa dipakai kalau app
 * mau jump ke konteks percakapan tertentu.
 */
data class FavoriteChat(
    val id: String,
    val topic: String? = null,
    val question: String? = null,
    val answer: String? = null,
    val conversationId: String? = null,
    val favorite: Boolean = true,
    val createdDate: Long? = null,
)