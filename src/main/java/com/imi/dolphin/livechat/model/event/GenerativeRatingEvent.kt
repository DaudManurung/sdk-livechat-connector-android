package com.imi.dolphin.livechat.model.event

data class GenerativeRatingEvent(
    val status: Status,
    val transactionId: String? = null,
    val generativeChatId: String? = null,
    val message: String? = null,
)