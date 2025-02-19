package com.imi.dolphin.livechat

import com.imi.dolphin.livechat.core.GsonCore
import com.imi.dolphin.livechat.core.data.DolphinCore

object DolphinLiveChat {
    lateinit var dolphinCore : DolphinCore


    fun init(httpUrl: String, wsUrl: String) {
        this.dolphinCore = DolphinCore(
            httpUrl = httpUrl, wsUrl = wsUrl
        )

        GsonCore
    }
}