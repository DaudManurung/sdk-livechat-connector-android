package com.imi.dolphin.livechat.helper


import com.imi.dolphin.livechat.model.event.DolphinChatEvent
import com.imi.dolphin.livechat.model.event.DolphinConnectEvent
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import timber.log.Timber

class DolphinEventPrinter : Timber.Tree() {

    init {
        // Subscribe to EventBus
        EventBus.getDefault().register(this)
    }

    // Handle events and log them
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onEvent(event: DolphinConnectEvent) {
        Timber.d("Event received: ${event.message}")
    }

    // Handle events and log them
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onEventChat(event: DolphinChatEvent) {
        Timber.d("Event chat received: ${event.chatId}")
    }

    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        // Handle logging as normal
        if (priority == 1) {
            Timber.d("Debug: $message")
        }
    }

    // Unsubscribe when not needed (e.g., in Activity or Fragment onDestroy)
    fun unsubscribe() {
        EventBus.getDefault().unregister(this)
    }
}
