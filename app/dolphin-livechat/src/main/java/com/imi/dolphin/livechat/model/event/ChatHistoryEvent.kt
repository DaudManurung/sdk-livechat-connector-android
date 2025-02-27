package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.DolphinChat

internal data class ChatHistoryEvent(
    var status : Status,
    var chatList : List<DolphinChat?> = ArrayList(),
    var message : String? = null,
)