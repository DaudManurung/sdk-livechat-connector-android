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
    // Echo dari parameter `favorite` yang dikirim di getFavoriteChats() — dipakai app buat
    // rute response ke section yang bener (mis. "Riwayat" vs "Favorit") kalau dua-duanya
    // di-fetch sekaligus.
    val favorite: Boolean = true,
    val message: String? = null,
)