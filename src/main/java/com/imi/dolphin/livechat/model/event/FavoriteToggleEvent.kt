package com.imi.dolphin.livechat.model.event

data class FavoriteToggleEvent(
    val status: Status,
    val generativeChatId: String,
    val isFavorite: Boolean,
    val message: String? = null,
)