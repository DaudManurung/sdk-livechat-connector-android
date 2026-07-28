package com.imi.dolphin.livechat.model

data class  DolphinAgent (
    var avatar : String? = null,
    var name : String? = null,
    var userId : String? = null,
    // true kalau pesan ini benar-benar berasal dari agent manusia (sudah terjadi handover),
    // false kalau masih ditangani bot/automation. Lihat BaseChatParser.convertMessageToAgent().
    var isHumanAgent : Boolean = false
)