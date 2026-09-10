package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.FavoriteChat

/**
 * Di-post lewat EventBus sebagai hasil dari [ChatConnector.getFavoriteChats].
 * `hasMore` dipakai kalau app mau implementasi pagination/load-more.
 */
data class FavoriteChatListEvent(
    val status: Status,
    val data: List<FavoriteChat> = emptyList(),
    val hasMore: Boolean = false,
    val page: Int = 0,
    val message: String? = null,
)