package com.imi.dolphin.livechat.model

import com.google.gson.annotations.SerializedName

internal data class TicketNumberResponse(
    @SerializedName("ticketNumber") val ticketNumber: String,
)
