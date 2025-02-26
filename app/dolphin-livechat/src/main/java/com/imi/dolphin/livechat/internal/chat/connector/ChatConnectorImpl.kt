package com.imi.dolphin.livechat.internal.chat.connector

import com.google.gson.Gson
import com.imi.dolphin.livechat.data.DolphinCore
import com.imi.dolphin.livechat.data.DolphinProfile
import com.imi.dolphin.livechat.event.DolphinChatEvent
import com.imi.dolphin.livechat.event.DolphinConnectEvent
import com.imi.dolphin.livechat.internal.chat.data.DolphinChat
import com.imi.dolphin.livechat.internal.chat.data.DolphinMessage
import com.imi.dolphin.livechat.internal.client.RetrofitClient
import com.imi.dolphin.livechat.internal.data.DolphinAccessToken
import com.imi.dolphin.livechat.internal.helper.AuthHelper.generateMD5
import com.imi.dolphin.livechat.internal.helper.ChatParser
import com.imi.dolphin.livechat.internal.helper.ChatParserImpl
import com.imi.dolphin.livechat.internal.helper.DolphinEventPrinter
import com.imi.dolphin.livechat.internal.helper.DolphinLiveChatHelper
import com.imi.dolphin.livechat.internal.helper.DolphinMessageChiper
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
import java.time.Instant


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
    var isAccessTokenExpired: Boolean = false;
    private lateinit var stompClient: StompClient
    var accessTokenModel: DolphinAccessToken? = null;
    var token: String = ""
    var sessionId: String? = ""
    private var compositeDisposable: CompositeDisposable = CompositeDisposable()
    var retrofitClient: RetrofitClient = RetrofitClient(httpUrl = dolphinCore.channelUrl)
    var dolphinEventPrinter: DolphinEventPrinter = DolphinEventPrinter()

    private val dolphinLiveChatApi: DolphinLiveChatApi =
        DolphinLiveChatApiImpl(dolphinCore = this.dolphinCore);

    val accessTokenDebug : String = "d977a6fc-55c9-4297-9945-4df7957556b2"

    @Throws(Exception::class)
    @Subscribe(threadMode = ThreadMode.MAIN)
    override fun connect() {

        if (accessTokenModel != null) {
            if (isTokenExpired()) {
                getAccessToken();
            } else {
                connectToStomp();
            }
        } else {
            getAccessToken();
        }
    }

    private fun getAccessToken() {
        compositeDisposable.add(
            dolphinLiveChatApi.getAccessToken().observeOn(AndroidSchedulers.mainThread())
                .subscribe({ data ->
                    accessTokenModel = data
                    refreshAccessToken()
                }, { t ->
                    Timber.tag("onFailedAT() message: ").e(t, t.localizedMessage)
                    EventBus.getDefault().post(
                        DolphinConnectEvent(
                            DolphinConnectEvent.ConnectStatus.FAILED, t.message
                        )
                    )
                })
        )
    }

    private fun isTokenExpired(): Boolean {
        val tokenExpire = Instant.ofEpochSecond(accessTokenModel!!.expiresIn)  // Convert from seconds to Instant
        val currentDate = Instant.now()  // Get the current time as an Instant
        return tokenExpire.isBefore(currentDate)  // Check if token expiry is before the current time
    }

    private fun refreshAccessToken() {
        compositeDisposable.add(
            dolphinLiveChatApi.getAccessToken(accessTokenModel?.refreshToken)
                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
                .subscribe({ data ->
                    accessTokenModel = data
                    if (!isAccessTokenExpired) {
                        connectToStomp()
                    }
                    isAccessTokenExpired = false
                }, { t ->
                    Timber.tag("onFailedRAT() message: ").e(t, t.localizedMessage)
                    EventBus.getDefault().post(
                        DolphinConnectEvent(
                            DolphinConnectEvent.ConnectStatus.FAILED, t.message
                        )
                    )
                })
        )
    }

    private fun connectToStomp() {
        token =
            "${dolphinProfile.username}${dolphinProfile.email}${dolphinProfile.phoneNumber}${dolphinProfile.uid}".generateMD5()

        val headers: MutableList<StompHeader> = ArrayList()
        headers.add(StompHeader(CONSTANT_ACCESS_TOKEN, accessTokenModel?.accessToken))
        headers.add(StompHeader(CONSTANT_NAME, dolphinProfile.username))
        headers.add(StompHeader(CONSTANT_EMAIL, dolphinProfile.email))
        headers.add(StompHeader(CONSTANT_PHONE, dolphinProfile.phoneNumber))
        headers.add(StompHeader(CONSTANT_TOKEN, null))
        headers.add(StompHeader(CONSTANT_UID, dolphinProfile.uid))
        headers.add(StompHeader(CONSTANT_CUSTOMER_ID, dolphinProfile.customerId))

//        stompClient = Stomp.over(
//            Stomp.ConnectionProvider.JWS,
//            DolphinLiveChatHelper.convertHttpUrlToWsUrl(dolphinCore.channelUrl) + "/webchat/websocket?access_token=" + accessTokenModel?.accessToken
//        )
        stompClient = Stomp.over(
            Stomp.ConnectionProvider.JWS,
            DolphinLiveChatHelper.convertHttpUrlToWsUrl(dolphinCore.channelUrl) + "/webchat/websocket?access_token=" + accessTokenDebug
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
        return stompClient
            .topic(TOPIC_MESSAGE_ENDPOINT + token, headers)
            .onBackpressureBuffer()
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ topicMessage: StompMessage -> onReceiveMessage(topicMessage.payload)},
                { throwable: Throwable? ->
                    Timber.tag("Failed toSubMessage").e(throwable, "Error on subscribe topic")
                    EventBus.getDefault().post(
                        DolphinConnectEvent(
                            DolphinConnectEvent.ConnectStatus.FAILED,
                            "failed to subscribe $throwable.message"
                        )
                    )
                })
    }

    private fun onReceiveMessage(payload: String) {
        try {
            val msg = Gson().fromJson(payload, DolphinMessage::class.java)
            val msgDecrypt: DolphinMessage = DolphinMessageChiper.decryptMessage(
                msg, "${dolphinCore.clientSecret}${accessTokenModel!!.accessToken}".generateMD5()
            )

            if (msg.token != null) {
                if (msg.message == null && msg.event == null) {
                    token = msgDecrypt.token!!
                    if (msgDecrypt.sessionId != null) {
                        sessionId = msgDecrypt.sessionId
                    }

                    compositeDisposable.add(subscribeAck())
                } else {
                    setEvent(msgDecrypt)
                }
            }
        } catch (e: java.lang.Exception) {
            Timber.tag(TAG).e(e)
        }
    }

    private fun setEvent(msg: DolphinMessage) {
        when (msg.event) {
            DolphinMessage.DISCONNECT -> Timber.tag(TAG).e("disconnect")
            DolphinMessage.TYPING -> postChatEvent(msg.transactionId, DolphinChatEvent.Type.INCOMING, DolphinChatEvent.Status.AGENT_TYPING)
            DolphinMessage.READ -> postChatEvent(msg.transactionId, DolphinChatEvent.Type.OUTGOING, DolphinChatEvent.Status.MESSAGE_READ)
            else -> incomingMessage(msg)
        }
    }

    private fun postChatEvent(transactionId: String?, type: DolphinChatEvent.Type, status: DolphinChatEvent.Status) {
        transactionId?.let {
            EventBus.getDefault().post(
                DolphinChatEvent(it, null, status, type)
            )
        }
    }

    private fun incomingMessage(msg: DolphinMessage) {
        lateinit var dolphinChat: DolphinChat
        val regexQuick = Regex(".*\\{replies.*")
        val regexButton = Regex(".*\\{button.*")

        val parser: ChatParser = ChatParserImpl(accessTokenModel?.accessToken!!)

        dolphinChat = when {
            msg.message?.matches(regexQuick) == true -> parser.parseQuickReply(msg)
            msg.message?.matches(regexButton) == true -> parser.parseButtonCarousel(msg)
            msg.message != null -> parser.parseTextMessage(msg)
            !msg.attUrl.isNullOrEmpty() && !msg.attFiletype.isNullOrEmpty() -> when {
                msg.attFiletype!!.contains(CONSTANT_TYPE_IMAGE) -> parser.parseMedia(msg, DolphinChat.Type.IMAGE)
                msg.attFiletype!!.contains(CONSTANT_TYPE_VIDEO) -> parser.parseMedia(msg, DolphinChat.Type.VIDEO)
                msg.attFiletype!!.contains(CONSTANT_TYPE_AUDIO) -> parser.parseMedia(msg, DolphinChat.Type.AUDIO)
                else -> parser.parseMedia(msg, DolphinChat.Type.DOCUMENT)
            }
            else -> return
        }


        Timber.tag("incomingMessage()").d(msg.message)
    }

    private fun subscribeAck(): Disposable {
        val headers = mutableListOf(
            StompHeader(CONSTANT_ACCESS_TOKEN, accessTokenDebug ?: ""),
            StompHeader(StompHeader.ACK, "client")
        )

        if (!stompClient.isConnected) {
            Timber.e("STOMP Client is not connected!")
            throw Exception()
        }

        //val topicPath = "$TOPIC_ACK_ENDPOINT${accessTokenModel?.accessToken}"
        val topicPath = "${TOPIC_ACK_ENDPOINT}${accessTokenDebug}"
        Timber.d("Subscribing to: $topicPath with headers: $headers")

        return stompClient
            .topic(topicPath, headers)
            .onBackpressureBuffer()
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .doOnSubscribe { Timber.d("Subscribed to $topicPath") }
            .doOnError { Timber.e(it, "Error on subscribing to $topicPath") }
            .doOnComplete { Timber.d("Subscription completed for $topicPath") }
            .subscribe({ topicMessage: StompMessage ->
                Timber.d("Received message: ${topicMessage.payload}")
                onReceiveMessageAck(topicMessage)
            }, { throwable ->
                Timber.tag("Failed toSubAck").e(throwable, "Error on subscribe ack")
                EventBus.getDefault().post(
                    DolphinConnectEvent(
                        DolphinConnectEvent.ConnectStatus.FAILED,
                        "failed to subscribe: ${throwable.message}"
                    )
                )
            })
    }


    private fun onReceiveMessageAck(stompMessage : StompMessage) {
        try {
            Timber.tag("onReceiveMessageAck").i(stompMessage.toString())
            EventBus.getDefault().post(
                DolphinChatEvent(
                    chatId = stompMessage.payload,
                    status = DolphinChatEvent.Status.MESSAGE_SENT,
                    type = DolphinChatEvent.Type.OUTGOING,
                )
            )
        } catch (e : Exception) {
            Timber.tag("onReceiveMessageAck").e("error here");
        }

    }
}