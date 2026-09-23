package com.imi.dolphin.livechat.connector

import com.imi.dolphin.livechat.helper.CryptoHelper.logThis
import com.imi.dolphin.livechat.model.event.ConnectEvent
import com.imi.dolphin.livechat.service.DolphinLiveChatApi
import com.imi.dolphin.livechat.service.DolphinLiveChatApiImpl
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Completable
import io.reactivex.rxjava3.core.CompletableTransformer
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import org.greenrobot.eventbus.EventBus
import timber.log.Timber


open class BaseChatConnector {
    companion object {
        private const val TAG = "DolphinConnect"
        private const val TOPIC_ACK_ENDPOINT = "/topic/ack-"
        const val TOPIC_MESSAGE_ENDPOINT = "/topic/message-"
        const val CONSTANT_NAME = "name"
        const val CONSTANT_EMAIL = "email"
        const val CONSTANT_PHONE = "phone"
        const val CONSTANT_CUSTOMER_ID = "customerId"
        const val CONSTANT_UID = "uid"
        const val CONSTANT_TOKEN = "token"
        const val CONSTANT_ACCESS_TOKEN = "accessToken"
        const val CONSTANT_TRANSACTION = "transaction"
        const val CONSTANT_STREAMING_TYPE = "streamingType"

        const val CONSTANT_TYPE_IMAGE = "image"
        const val CONSTANT_TYPE_DOCUMENT = "document"
        const val CONSTANT_TYPE_AUDIO = "audio"
        const val CONSTANT_TYPE_VIDEO = "video"
    }

    fun applySchedulers(): CompletableTransformer {
        return CompletableTransformer { upstream: Completable ->
            upstream
                .unsubscribeOn(Schedulers.newThread())
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
        }
    }


}