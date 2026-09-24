package com.imi.dolphin.livechat.model

import com.google.gson.annotations.SerializedName

/** Response GET /webchat/generating/status — polling status generate AI (mis. GENERATED). */
internal data class GeneratingStatusResponse(
    @SerializedName("status") val status: String,
    @SerializedName("ticketId") val ticketId: String,
)
