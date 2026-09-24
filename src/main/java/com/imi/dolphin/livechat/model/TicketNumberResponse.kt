package com.imi.dolphin.livechat.model

import com.google.gson.annotations.SerializedName

/** Response POST /ticketNumber — ticket number aktif untuk session ini. */
internal data class TicketNumberResponse(
    @SerializedName("ticketNumber") val ticketNumber: String,
)
