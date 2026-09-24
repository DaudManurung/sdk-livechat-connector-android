package com.imi.dolphin.livechat.model.event

/** Di-post lewat EventBus sebagai hasil dari [ChatConnector.deleteHistoryItem]. */
data class HistoryDeleteEvent(
    val status: Status,
    val ticketNumber: String,
    val message: String? = null,
)
