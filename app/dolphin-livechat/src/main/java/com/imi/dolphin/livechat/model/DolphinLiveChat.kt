package com.imi.dolphin.livechat.model

import com.imi.dolphin.livechat.data.DolphinCore
import com.imi.dolphin.livechat.data.DolphinProfile

interface DolphinLiveChat {

    fun init(dolphinCore : DolphinCore)

    fun getConnector(dolphinProfile: DolphinProfile) : DolphinLiveChatConnector

}