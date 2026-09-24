package com.imi.dolphin.livechat.model

import com.google.gson.annotations.SerializedName

/** Response POST /webchat/panel/history — daftar ticket/sesi percakapan (bukan per-pesan). */
internal data class PanelHistoryResponse(
    @SerializedName("retentionDays") val retentionDays: Int? = null,
    @SerializedName("hasMore") val hasMore: Boolean = false,
    @SerializedName("items") val items: List<PanelHistoryItem> = emptyList(),
)

internal data class PanelHistoryItem(
    @SerializedName("ticketNumber") val ticketNumber: String,
    @SerializedName("firstMessageDate") val firstMessageDate: Long,
    @SerializedName("ticketStatus") val ticketStatus: String? = null,
    @SerializedName("topicMessage") val topicMessage: String? = null,
    @SerializedName("agentAssigned") val agentAssigned: Boolean = false,
)
