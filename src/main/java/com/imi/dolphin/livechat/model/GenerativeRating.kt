package com.imi.dolphin.livechat.model

enum class GenerativeRatingType {
    NONE, UP, DOWN
}

internal data class GenerativeRatingRequest(
    val id: String,
    val rating: String?,
    val ratingFeedback: String? = null,
)