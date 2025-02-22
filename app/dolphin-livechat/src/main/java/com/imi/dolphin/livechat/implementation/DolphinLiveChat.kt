package com.imi.dolphin.livechat.implementation

import com.imi.dolphin.livechat.data.DolphinProfile
import com.imi.dolphin.livechat.internal.helper.DolphinLiveChatHelper
import com.imi.dolphin.livechat.data.DolphinCore
import com.imi.dolphin.livechat.model.DolphinLiveChat

internal class DolphinLiveChat : DolphinLiveChat{
    lateinit var dolphinCore : DolphinCore

    override fun init(dolphinCore: DolphinCore) {
        this.dolphinCore = dolphinCore
    }

    override fun getConnector(dolphinProfile: DolphinProfile) : DolphinLiveChatConnector {
        return DolphinLiveChatConnector(dolphinProfile = dolphinProfile);
    }
}