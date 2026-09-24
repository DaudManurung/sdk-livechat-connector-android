package com.imi.dolphin.livechat.model

/**
 * Satu entri chat yang di-favorite/riwayat generative user.
 *
 * `id` = chat_id generative (bukan transactionId), dipakai buat toggle favorite lewat
 * [ChatConnector.toggleFavoriteChat]. `conversationId` bisa dipakai kalau app
 * mau jump ke konteks percakapan tertentu.
 *
 * SDK belum punya method yang langsung mem-parse response ke model ini (belum ada endpoint
 * list yang dikonfirmasi menggantikan /dolphin/apiv1/graph/generative/history yang lama) —
 * app yang mau pakai model ini perlu parse manual dari [ChatConnector]-level API lain
 * (mis. panel/tickethistory) begitu shape response-nya dikonfirmasi.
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