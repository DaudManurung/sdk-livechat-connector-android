package com.imi.dolphin.livechat.model

import com.google.gson.annotations.SerializedName

internal data class GeneratingStatusResponse(
    @SerializedName("status") val status: String,
    @SerializedName("ticketId") val ticketId: String,
)
