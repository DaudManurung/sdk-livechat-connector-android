package com.imi.dolphin.livechat.model.event

/**
 * Di-post lewat EventBus sebagai hasil dari [ChatConnector.toggleFavoriteChat].
 * App update icon bintang berdasarkan [isFavorite].
 */
data class FavoriteToggleEvent(
    val status: Status,
    val generativeChatId: String,
    val isFavorite: Boolean,
    val message: String? = null,
)