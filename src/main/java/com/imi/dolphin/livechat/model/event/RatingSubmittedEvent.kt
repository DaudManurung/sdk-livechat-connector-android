package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.GenerativeRatingType

data class RatingSubmittedEvent(
    val status: Status,
    val generativeChatId: String,
    val rating: GenerativeRatingType,
    val message: String? = null,
)