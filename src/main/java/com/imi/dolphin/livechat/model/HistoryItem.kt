package com.imi.dolphin.livechat.model

/**
 * Satu entri riwayat percakapan (level ticket/sesi) di panel history — dipakai buat
 * drawer "Riwayat". Klik item ini bisa dipakai buat load pesan-pesannya lewat
 * [ChatConnector.getTicketHistory] (pakai [ticketNumber]).
 */
data class HistoryItem(
    val ticketNumber: String,
    val firstMessageDate: Long,
    val ticketStatus: String? = null,
    val topicMessage: String? = null,
    val agentAssigned: Boolean = false,
)
