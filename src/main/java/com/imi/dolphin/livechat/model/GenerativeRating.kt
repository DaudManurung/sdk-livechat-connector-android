package com.imi.dolphin.livechat.model

/**
 * Rating 👍/👎 untuk pesan hasil AI generative — FITUR BARU, terpisah dari
 * [QuickReplyReactionType] (reaction bar lama berbasis marker `{like-survey:...}`).
 *
 * Mekanisme ini pakai REST API murni (bukan STOMP), dan hanya berlaku untuk pesan
 * yang sudah mencapai `Chat.State.GENERATED`. Lihat `StompConnector.fetchGenerativeChatId()`
 * dan `StompConnector.sendGenerativeRating()`.
 */
enum class GenerativeRatingType {
    NONE, UP, DOWN
}

/** Body JSON untuk POST /webchat/generative/rating (persis format di web bundle). */
internal data class GenerativeRatingRequest(
    val id: String,
    val rating: String?,
    val ratingFeedback: String? = null,
)