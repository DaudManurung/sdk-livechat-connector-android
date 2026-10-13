package com.imi.dolphin.livechat.model.event

data class HandoverEvent(
    val toHumanAgent: Boolean,
    val agentName: String? = null,
    val agentAvatar: String? = null,
    val transactionId: String? = null,
)