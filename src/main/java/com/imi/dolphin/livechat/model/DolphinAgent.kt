package com.imi.dolphin.livechat.model

data class  DolphinAgent (
    var avatar : String? = null,
    var name : String? = null,
    var userId : String? = null,
    var isHumanAgent : Boolean = false
)