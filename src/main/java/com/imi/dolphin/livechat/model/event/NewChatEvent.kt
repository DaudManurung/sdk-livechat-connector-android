package com.imi.dolphin.livechat.model.event

/** Di-post lewat EventBus sebagai hasil dari [ChatConnector.startNewChat]. */
data class NewChatEvent(
    val status: Status,
    val message: String? = null,
)
