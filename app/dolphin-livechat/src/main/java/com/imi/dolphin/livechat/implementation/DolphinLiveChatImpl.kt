package com.imi.dolphin.livechat.implementation

import com.imi.dolphin.livechat.DolphinLiveChat
import com.imi.dolphin.livechat.data.DolphinCore
import com.imi.dolphin.livechat.data.DolphinProfile
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import timber.log.Timber

internal class DolphinLiveChatImpl : DolphinLiveChat {
    private lateinit var dolphinCore : DolphinCore

    fun Timber.taggedLog(message: String) {
        val tag = Throwable().stackTrace[1].methodName
        Timber.tag(tag).d(message)
    }

    init {
        Timber.plant(Timber.DebugTree())
    }

    override fun init(dolphinCore: DolphinCore) {
        this.dolphinCore = dolphinCore
    }


    override fun getConnector(dolphinProfile: DolphinProfile) : DolphinLiveChatConnectorImpl {
        return DolphinLiveChatConnectorImpl(dolphinCore = this.dolphinCore ,dolphinProfile = dolphinProfile);
    }
}