package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.HistoryItem

data class HistoryListEvent(
    val status: Status,
    val items: List<HistoryItem> = emptyList(),
    val hasMore: Boolean = false,
    val message: String? = null,
)
