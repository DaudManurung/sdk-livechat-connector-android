package com.imi.dolphin.livechat.model.event

internal data class DolphinChatHistoryEvent(
    var status : String,
//    var dolphinChats : List<DolphinChat>,
    var message : String,
)