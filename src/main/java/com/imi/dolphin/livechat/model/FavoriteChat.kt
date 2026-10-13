package com.imi.dolphin.livechat.model

data class FavoriteChat(
    val id: String,
    val topic: String? = null,
    val question: String? = null,
    val answer: String? = null,
    val conversationId: String? = null,
    val favorite: Boolean = true,
    val createdDate: Long? = null,
)