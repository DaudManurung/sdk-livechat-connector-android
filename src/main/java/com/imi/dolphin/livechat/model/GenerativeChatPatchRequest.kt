package com.imi.dolphin.livechat.model

/**
 * Body JSON untuk PATCH /apiv1/graph/generative/chat — satu endpoint yang dipakai
 * oleh BOTH rating thumbs dan toggle favorite. Field null = tidak di-update server.
 */
internal data class GenerativeChatPatchRequest(
    val id: String,
    val rating: String? = null,
    val ratingFeedback: String? = null,
    val favorite: Boolean? = null,
)