package com.imi.dolphin.livechat.model.event

data class NewChatEvent(
    val status: Status,
    val message: String? = null,
)
