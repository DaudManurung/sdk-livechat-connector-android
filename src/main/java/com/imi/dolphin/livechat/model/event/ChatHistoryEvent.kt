package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.Chat

data class ChatHistoryEvent(
    var status : Status,
    var chatList : List<Chat?> = ArrayList(),
    var message : String? = null,
)