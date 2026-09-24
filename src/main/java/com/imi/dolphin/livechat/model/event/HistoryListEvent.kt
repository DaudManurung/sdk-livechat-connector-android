package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.HistoryItem

/**
 * Di-post lewat EventBus sebagai hasil dari [ChatConnector.getHistoryList].
 * `hasMore` dipakai buat tombol "Lihat lebih banyak" — panggil ulang [ChatConnector.getHistoryList]
 * dengan `count` yang lebih besar (endpoint-nya gak punya param page, cuma count).
 */
data class HistoryListEvent(
    val status: Status,
    val items: List<HistoryItem> = emptyList(),
    val hasMore: Boolean = false,
    val message: String? = null,
)
