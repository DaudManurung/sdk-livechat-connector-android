package com.imi.dolphin.livechat.connector

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Completable
import io.reactivex.rxjava3.core.CompletableTransformer
import io.reactivex.rxjava3.schedulers.Schedulers


open class BaseChatConnector {
    companion object {
        private const val TAG = "DolphinConnect"
        private const val TOPIC_ACK_ENDPOINT = "/topic/ack-"
        private const val TOPIC_MESSAGE_ENDPOINT = "/topic/message-"
        private const val CONSTANT_NAME = "name"
        private const val CONSTANT_EMAIL = "email"
        private const val CONSTANT_PHONE = "phone"
        private const val CONSTANT_CUSTOMER_ID = "customerId"
        private const val CONSTANT_UID = "uid"
        private const val CONSTANT_TOKEN = "token"
        private const val CONSTANT_ACCESS_TOKEN = "accessToken"
        const val CONSTANT_TRANSACTION = "transaction"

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