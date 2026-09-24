package com.imi.dolphin.livechat.model

/**
 * Body JSON untuk POST /webchat/generative/rating — satu endpoint yang dipakai
 * oleh BOTH rating thumbs dan toggle favorite. Field null = tidak di-update server.
 */
internal data class GenerativeChatPatchRequest(
    val id: String,
    val rating: String? = null,
    val ratingFeedback: String? = null,
    val favorite: Boolean? = null,
)