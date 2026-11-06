package com.imi.dolphin.livechat.model

internal data class GenerativeChatPatchRequest(
    val id: String,
    val rating: String? = null,
    val ratingFeedback: String? = null,
    val favorite: Boolean? = null,
)