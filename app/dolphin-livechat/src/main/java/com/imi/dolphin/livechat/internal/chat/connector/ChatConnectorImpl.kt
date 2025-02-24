package com.imi.dolphin.livechat.internal.chat.connector

import com.imi.dolphin.livechat.data.DolphinCore
import com.imi.dolphin.livechat.data.DolphinProfile
import com.imi.dolphin.livechat.internal.chat.data.DolphinConnectEvent
import com.imi.dolphin.livechat.internal.client.RetrofitClient
import com.imi.dolphin.livechat.internal.data.DolphinAccessToken
import com.imi.dolphin.livechat.internal.helper.DolphinLiveChatHelper
import com.imi.dolphin.livechat.internal.service.DolphinLiveChatApi
import com.imi.dolphin.livechat.internal.service.DolphinLiveChatApiImpl
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.disposables.Disposable
import io.reactivex.rxjava3.schedulers.Schedulers
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import timber.log.Timber
import ua.naiksoftware.stomp.Stomp
import ua.naiksoftware.stomp.StompClient
import ua.naiksoftware.stomp.dto.LifecycleEvent
import ua.naiksoftware.stomp.dto.StompHeader
import ua.naiksoftware.stomp.dto.StompMessage


internal class ChatConnectorImpl(
    private val dolphinCore: DolphinCore,
    private val dolphinProfile: DolphinProfile,
) : ChatConnector {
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
        private const val CONSTANT_TRANSACTION = "transaction"

        const val CONSTANT_TYPE_IMAGE = "image"
        const val CONSTANT_TYPE_DOCUMENT = "document"
        const val CONSTANT_TYPE_AUDIO = "audio"
        const val CONSTANT_TYPE_VIDEO = "video"
    }

    var statusConnect: Boolean = false;
    var isAccessTokenExpired : Boolean = false;
    lateinit var stompClient: StompClient
    var accessTokenModel: DolphinAccessToken? = null;

    private var compositeDisposable: CompositeDisposable = CompositeDisposable()
    var retrofitClient: RetrofitClient = RetrofitClient(httpUrl = dolphinCore.channelUrl)

    private val dolphinLiveChatApi: DolphinLiveChatApi =
        DolphinLiveChatApiImpl(dolphinCore = this.dolphinCore);


    @Throws(Exception::class)
    @Subscribe(threadMode = ThreadMode.MAIN)
    override fun connect() {

        if (accessTokenModel != null) {
            if (isAccessTokenExpired) {
                getAccessToken();
            } else {
                connectToStomp();
            }
        } else {
            getAccessToken();
        }
    }

    private fun getAccessToken() {
        compositeDisposable.add(dolphinLiveChatApi.getAccessToken()
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                { data ->
                    accessTokenModel = data
                    refreshAccessToken()
                },
                { t ->
                    Timber.tag("onFailedAT() message: ").e(t, t.localizedMessage)
                    EventBus.getDefault().post(
                        DolphinConnectEvent(
                            DolphinConnectEvent.ConnectStatus.FAILED,
                            t.message
                        )
                    )
                }
            ))
    }

    private fun refreshAccessToken() {
        compositeDisposable.add(dolphinLiveChatApi.getAccessToken(accessTokenModel?.refreshToken)
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                { data ->
                    accessTokenModel = data
                    if (!isAccessTokenExpired) {
                        connectToStomp()
                    }
                    isAccessTokenExpired = false
                },
                { t ->
                    Timber.tag("onFailedRAT() message: ").e(t, t.localizedMessage)
                    EventBus.getDefault().post(
                        DolphinConnectEvent(
                            DolphinConnectEvent.ConnectStatus.FAILED,
                            t.message
                        )
                    )
                }
            ))
    }

    private fun connectToStomp() {
        val headers: MutableList<StompHeader> = ArrayList()
        headers.add(StompHeader(CONSTANT_ACCESS_TOKEN, accessTokenModel?.accessToken))
        headers.add(StompHeader(CONSTANT_NAME, dolphinProfile.username))
        headers.add(StompHeader(CONSTANT_EMAIL, dolphinProfile.email))
        headers.add(StompHeader(CONSTANT_PHONE, dolphinProfile.phoneNumber))
        headers.add(StompHeader(CONSTANT_TOKEN, null))
        headers.add(StompHeader(CONSTANT_UID, dolphinProfile.uid))
        headers.add(StompHeader(CONSTANT_CUSTOMER_ID, dolphinProfile.customerId))

        stompClient = Stomp.over(
            Stomp.ConnectionProvider.JWS,
            DolphinLiveChatHelper.convertHttpUrlToWsUrl(dolphinCore.channelUrl) + "/webchat/websocket?access_token=" + accessTokenModel?.accessToken
        )
        stompClient.withClientHeartbeat(25000).withServerHeartbeat(25000)

        compositeDisposable.add(stompLifeCycle())
        compositeDisposable.add(subscribeMessage())

        stompClient.connect(headers)
    }

    private fun stompLifeCycle(): Disposable {
        return stompClient.lifecycle().onBackpressureBuffer().subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread()).subscribe { lifecycleEvent: LifecycleEvent ->
                when (lifecycleEvent.type) {
                    LifecycleEvent.Type.OPENED -> {
                        Timber.tag("onOpened()").i("Stomp connection opened")
                        doChangeStatusConnect(true)
                        EventBus.getDefault()
                            .post(DolphinConnectEvent(DolphinConnectEvent.ConnectStatus.SUCCESS))

                    }

                    LifecycleEvent.Type.ERROR -> {
                        Timber.tag("onError()")
                            .e(lifecycleEvent.exception, "Stomp connection error")
                        doChangeStatusConnect(false)
                        EventBus.getDefault().post(
                            DolphinConnectEvent(
                                DolphinConnectEvent.ConnectStatus.FAILED,
                                "Stomp connection error: " + lifecycleEvent.message
                            )
                        )
                    }

                    LifecycleEvent.Type.CLOSED -> {
                        Timber.tag("onClosed()").i("Stomp connection closed")
                        doChangeStatusConnect(false)
                        EventBus.getDefault()
                            .post(DolphinConnectEvent(DolphinConnectEvent.ConnectStatus.CLOSE))
                    }

                    LifecycleEvent.Type.FAILED_SERVER_HEARTBEAT -> {
                        Timber.tag("onFailedServer()")
                            .e(lifecycleEvent.exception, "Stomp failed server heartbeat")
                        doChangeStatusConnect(false)
                        EventBus.getDefault().post(
                            DolphinConnectEvent(
                                DolphinConnectEvent.ConnectStatus.FAILED,
                                "Stomp failed server heartbeat"
                            )
                        )
                    }
                }
            }
    }

    fun doChangeStatusConnect(value: Boolean) {
        statusConnect = value
    }

    private fun subscribeMessage(): Disposable {
        val headers: MutableList<StompHeader> = ArrayList()
        headers.add(StompHeader(CONSTANT_ACCESS_TOKEN, accessTokenModel?.accessToken))
        return stompClient.topic(TOPIC_MESSAGE_ENDPOINT + dolphinCore.basicToken, headers)
            .onBackpressureBuffer().subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ topicMessage: StompMessage -> onReceiveMessage(topicMessage.payload) },
                { throwable: Throwable? ->
                    Timber.tag("Failed toSubMessage").e(throwable, "Error on subscribe topic")
                })
    }

    private fun onReceiveMessage(payload: String) {

    }

}