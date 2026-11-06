package com.imi.dolphin.livechat.model.event

data class HistoryDeleteEvent(
    val status: Status,
    val ticketNumber: String,
    val message: String? = null,
)
