package com.imi.dolphin.livechat.model

data class HistoryItem(
    val ticketNumber: String,
    val firstMessageDate: Long,
    val ticketStatus: String? = null,
    val topicMessage: String? = null,
    val agentAssigned: Boolean = false,
)
