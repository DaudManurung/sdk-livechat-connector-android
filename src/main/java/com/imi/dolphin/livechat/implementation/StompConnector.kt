package com.imi.dolphin.livechat.implementation

import android.util.Log
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.imi.dolphin.livechat.connector.BaseChatConnector
import com.imi.dolphin.livechat.helper.AuthHelper
import com.imi.dolphin.livechat.helper.AuthHelper.generateMD5
import com.imi.dolphin.livechat.helper.ChatHistoryParser
import com.imi.dolphin.livechat.helper.ChatHistoryParserImpl
import com.imi.dolphin.livechat.helper.ChatParser
import com.imi.dolphin.livechat.helper.ChatParserImpl
import com.imi.dolphin.livechat.helper.CryptoHelper
import com.imi.dolphin.livechat.helper.CryptoHelper.logThis
import com.imi.dolphin.livechat.helper.DolphinLiveChatHelper
import com.imi.dolphin.livechat.helper.DolphinMessageChiper
import com.imi.dolphin.livechat.helper.TimberHelper
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.ChatPayload
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import com.imi.dolphin.livechat.model.event.ChatEvent
import com.imi.dolphin.livechat.model.event.ChatHistoryEvent
import com.imi.dolphin.livechat.model.event.ConnectEvent
import com.imi.dolphin.livechat.model.event.QueueEvent
import com.imi.dolphin.livechat.model.event.Status
import com.imi.dolphin.livechat.service.DolphinLiveChatApi
import com.imi.dolphin.livechat.service.DolphinLiveChatApiImpl
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.disposables.Disposable
import io.reactivex.rxjava3.schedulers.Schedulers
import org.greenrobot.eventbus.EventBus
import org.json.JSONObject
import timber.log.Timber
import ua.naiksoftware.stomp.Stomp
import ua.naiksoftware.stomp.StompClient
import ua.naiksoftware.stomp.dto.LifecycleEvent
import ua.naiksoftware.stomp.dto.StompCommand
import ua.naiksoftware.stomp.dto.StompHeader
import ua.naiksoftware.stomp.dto.StompMessage
import java.io.File
import java.util.Base64
import java.util.Calendar


internal class StompConnector(val dolphinCore: DolphinCore, private val dolphinProfile: DolphinProfile) :
    BaseChatConnector() {
    companion object {
        const val TOPIC_ACK_ENDPOINT: String = "/topic/ack-"
        const val TOPIC_MESSAGE_ENDPOINT: String = "/topic/message-"
        const val WEBCHAT_WEBSOCKET_ENDPOINT: String = "/webchat/websocket?access_token="
        val REGEX_QUICK_REPLY = Regex(".*\\{replies.*")
        val REGEX_BUTTON = Regex(".*\\{button.*")
    }

    private var compositeDisposable: CompositeDisposable = CompositeDisposable();

    private var dolphinAccessToken: DolphinAccessToken = DolphinAccessToken()
    private val dolphinLiveChatApi: DolphinLiveChatApi = DolphinLiveChatApiImpl(dolphinCore)

    private val chatHistoryParser : ChatHistoryParser = ChatHistoryParserImpl(dolphinCore, dolphinAccessToken)

    private lateinit var stompClient: StompClient
    private var sessionId : String = ""
    private var sessionToken: String = AuthHelper.generateBasicToken(dolphinCore)
    private var sessionUid : String = ""
    private var clientToken : String = ""

    fun disconnect() {
        compositeDisposable.dispose()
        stompClient.takeIf { it.isConnected }?.run {
            disconnect()
        }
        resetCompositeDisposable()
    }

    private fun resetCompositeDisposable() {
        compositeDisposable.takeIf { !it.isDisposed }?.dispose()
        compositeDisposable = CompositeDisposable()
    }

    fun connect() {
        if (dolphinAccessToken.accessToken.isNullOrEmpty() || dolphinAccessToken.isTokenExpired()) {
            getAccessToken();
        } else {
            if (sessionUid.isNotEmpty()) {
                connectToStomp();
            } else {
                populateSessionUid()
            }

        }
    }

    private fun populateSessionUid() {
        compositeDisposable.add(
            dolphinLiveChatApi.getUid(dolphinProfile.username, dolphinProfile.phoneNumber, dolphinProfile.email).observeOn(AndroidSchedulers.mainThread())
                .subscribe({ data ->
                    sessionUid = data
                    dolphinProfile.uid = sessionUid
                    connect()
                }, { error ->
                    Timber.logThis().e(error)
                    EventBus.getDefault().post(
                        ConnectEvent(
                            error.message,
                            ConnectEvent.Status.FAILED
                        )
                    )
                })
        )
    }

    private fun connectToStomp() {
        val wsUrl = DolphinLiveChatHelper.convertHttpUrlToWsUrl(dolphinCore.channelUrl)
        val uri = "$wsUrl$WEBCHAT_WEBSOCKET_ENDPOINT${dolphinAccessToken.accessToken}"
        sessionToken = AuthHelper.generatePlainToken(dolphinProfile);

        // Create STOMP client
        stompClient = Stomp.over(
            Stomp.ConnectionProvider.JWS, uri
        )
            .withClientHeartbeat(25000)
            .withServerHeartbeat(25000)

        // Add STOMP life cycle disposable
        compositeDisposable.add(subscribeToLifeCycleStomp())
        // Add STOMP message subscribe disposable
        compositeDisposable.add(subscribeToMessageStomp())

        // Connect STOMP
        stompClient.connect(buildStompHeader());
    }

    private fun buildStompHeader(): MutableList<StompHeader> {
        return mutableListOf(
            StompHeader(CONSTANT_UID, sessionUid),
            StompHeader(CONSTANT_CUSTOMER_ID, dolphinProfile.customerId.orEmpty()),
            StompHeader(CONSTANT_NAME, dolphinProfile.username),
            StompHeader(CONSTANT_EMAIL, dolphinProfile.email),
            StompHeader(CONSTANT_PHONE, dolphinProfile.phoneNumber),
            StompHeader(CONSTANT_ACCESS_TOKEN, dolphinAccessToken.accessToken),
            StompHeader(CONSTANT_TOKEN, sessionToken)
        )
    }


    private fun getAccessToken() {
        compositeDisposable.add(
            dolphinLiveChatApi.getAccessToken().observeOn(AndroidSchedulers.mainThread())
                .subscribe({ data ->
                    dolphinAccessToken = data
                    refreshAccessToken()
                }, { error ->
                    Timber.logThis().e(error)
                    EventBus.getDefault().post(
                        ConnectEvent(
                            error.message,
                            ConnectEvent.Status.FAILED
                        )
                    )
                })
        )
    }

    private fun refreshAccessToken() {
        compositeDisposable.add(
            dolphinLiveChatApi.getAccessToken(dolphinAccessToken.refreshToken)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ data ->
                    dolphinAccessToken = data
                    if (!dolphinAccessToken.isTokenExpired()) {
                        connect()
                    }
                }, { error ->
                    Timber.logThis().e(error)
                    EventBus.getDefault().post(
                        ConnectEvent(
                            error.message,
                            ConnectEvent.Status.FAILED
                        )
                    )
                })
        )
    }

    private fun subscribeToLifeCycleStomp(): Disposable {
        return stompClient.lifecycle()
            .subscribeOn(Schedulers.io()) // Ensure lifecycle subscription happens in the background
            .observeOn(AndroidSchedulers.mainThread()) // Process lifecycle events on main thread
            .onBackpressureDrop { dropped ->
                Timber.w("Dropped STOMP lifecycle event: $dropped")
            } // Prevents excessive memory usage
            .subscribe(
                { lifecycleEvent -> onReceiveLifeCycleStomp(lifecycleEvent) },
                { error -> Timber.logThis().e(error, "Error in STOMP lifecycle subscription") }
            )
    }

    private fun onReceiveLifeCycleStomp(lifecycleEvent: LifecycleEvent) {
        when (lifecycleEvent.type) {
            LifecycleEvent.Type.OPENED -> {
                Timber.logThis().i("STOMP connection opened.")
                getQueue()
                getConversation()
                EventBus.getDefault().post(ConnectEvent(status = ConnectEvent.Status.SUCCESS))

            }

            LifecycleEvent.Type.ERROR -> {
                val message = "STOMP connection error : ${lifecycleEvent.message}"
                Timber.logThis().e(message)
                EventBus.getDefault().post(
                    ConnectEvent(
                        message,
                        ConnectEvent.Status.FAILED,
                    )
                )
            }

            LifecycleEvent.Type.CLOSED -> {
                Timber.logThis().i("STOMP connection closed.")
                EventBus.getDefault().post(ConnectEvent(status = ConnectEvent.Status.CLOSE))
            }

            LifecycleEvent.Type.FAILED_SERVER_HEARTBEAT -> {
                val message = "STOMP failed server heartbeat..."
                Timber.logThis().i(message)
                EventBus.getDefault().post(
                    ConnectEvent(
                        message, ConnectEvent.Status.FAILED
                    )
                )
            }

            else -> return
        }
    }

    private fun getQueue() {
        if (dolphinCore.enableChatQueue) {
            compositeDisposable.add(dolphinLiveChatApi.getQueue(
                token = sessionToken,
                accessToken = dolphinAccessToken.refreshToken.orEmpty(),
                accountId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
            ).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
                .subscribe({ queue -> EventBus.getDefault().post(QueueEvent(queue)) },
                    { error -> TimberHelper.logThis().e(error, error.localizedMessage) }))

        }
    }

    private fun getConversation() {
        if (dolphinCore.enableChatHistory) {
            val socialId: String = dolphinProfile.phoneNumber + "-" + dolphinProfile.username
            compositeDisposable.add(
                dolphinLiveChatApi.getConversation(sessionToken, socialId, dolphinAccessToken.accessToken.orEmpty(), chatHistoryParser).subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread()).subscribe({ conversation ->
                        EventBus.getDefault().post(
                            ChatHistoryEvent(
                                Status.SUCCESS, chatList = conversation, message = null
                            )
                        )
                        Timber.i(conversation.toString())
                    }, { error -> TimberHelper.logThis().e(error, error.localizedMessage) }),
            )
        }
    }

    private fun subscribeToMessageStomp(): Disposable {
        val headers = mutableListOf(
            StompHeader(CONSTANT_ACCESS_TOKEN, dolphinAccessToken.accessToken)
        )

        return stompClient.topic(
            "$TOPIC_MESSAGE_ENDPOINT$sessionToken", headers
        )
            .onBackpressureBuffer()
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .onBackpressureDrop { dropped ->
                Timber.w("Dropped STOMP lifecycle event: $dropped")
            } // Prevents excessive memory usage
            .subscribe({ stompMessage -> onReceiveMessageStomp(stompMessage) },
                { error ->
                    Timber.e(error, error.message)
                    EventBus.getDefault().post(
                        ConnectEvent(
                            error.message,
                            ConnectEvent.Status.FAILED,
                        )
                    )
                })
    }

    private fun onReceiveMessageStomp(stompMessage: StompMessage) {
        requireNotNull(dolphinAccessToken.accessToken)

        // Convert stomp message to chatPayload(Encrypted)
        val chatPayloadEncrypted = Gson().fromJson(stompMessage.payload, ChatPayload::class.java)

        // Decrypt chatPayload
        val key : String = when (dolphinCore.multiSession) {
            true -> dolphinCore.basicToken
            else -> dolphinAccessToken.accessToken.orEmpty()
        }

        val chatPayload: ChatPayload = DolphinMessageChiper.decryptMessage(
            chatPayloadEncrypted, CryptoHelper.generateCipherKey(
                dolphinCore.clientSecret, key
            )
        )

        if (chatPayloadEncrypted.token != null) {
            if (chatPayloadEncrypted.message == null && chatPayloadEncrypted.event == null) {
                sessionToken = chatPayload.token.orEmpty()
                val sessionId = chatPayload.sessionId;

                if (!sessionId.isNullOrEmpty()) {
                    this.sessionId = sessionId
                    Timber.d("session id is set, session id : ${this.sessionId}")
                    sendTriggerMenu()
                }

                compositeDisposable.add(subscribeToAckStomp())
            } else {
                processReceiveMessageStomp(chatPayload)
            }
        } else {
            Timber.logThis().e("No token received on receive message.")
        }
    }

    private fun subscribeToAckStomp(): Disposable {
        val headers = mutableListOf(
            StompHeader(CONSTANT_ACCESS_TOKEN, dolphinAccessToken.accessToken),
            StompHeader(StompHeader.ACK, "client")
        )

        return stompClient.topic(
            "$TOPIC_ACK_ENDPOINT${dolphinAccessToken.accessToken}", headers
        )
            .onBackpressureBuffer()
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .onBackpressureDrop { dropped ->
                Timber.w("Dropped STOMP lifecycle event: $dropped")
            } // Prevents excessive memory usage
            .subscribe(
                { stompMessage -> onReceiveAckStomp(stompMessage) },
                { error ->
                    Timber.e(error, error.message)
                    EventBus.getDefault().post(
                        ConnectEvent(
                            error.message,
                            ConnectEvent.Status.FAILED,
                        )
                    )
                },
            )
    }

    private fun onReceiveAckStomp(stompMessage: StompMessage) {
        EventBus.getDefault().post(
            ChatEvent(
                chatId = stompMessage.payload,
                status = ChatEvent.Status.MESSAGE_SENT,
                type = ChatEvent.Type.OUTGOING,
            )
        )
    }

    private fun processReceiveMessageStomp(chatPayload: ChatPayload) {
        when (chatPayload.event) {
            ChatPayload.DISCONNECT -> Timber.logThis().i("Connection disconnect.")
            ChatPayload.READ -> chatPayload.transactionId?.let {
                EventBus.getDefault().post(
                    ChatEvent(
                        it, null, ChatEvent.Status.MESSAGE_READ, ChatEvent.Type.OUTGOING
                    )
                )
                Timber.i("Incoming event : Agent read.")
            }

            ChatPayload.TYPING -> chatPayload.transactionId?.let {
                EventBus.getDefault().post(
                    ChatEvent(
                        it, null, ChatEvent.Status.AGENT_TYPING, ChatEvent.Type.INCOMING
                    )
                )
                Timber.i("Incoming event : Agent typing...")
            }

            else -> processIncomingChat(chatPayload)
        }
    }


    private fun processIncomingChat(chatPayload: ChatPayload) {

        val parser: ChatParser =
            ChatParserImpl(dolphinCore, dolphinAccessToken)

        val chat: Chat? = when {
            chatPayload.message?.matches(REGEX_QUICK_REPLY) == true -> parser.parseQuickReply(
                chatPayload
            )

            chatPayload.message?.matches(REGEX_BUTTON) == true -> parser.parseButtonCarousel(
                chatPayload
            )

            !chatPayload.message.isNullOrEmpty() -> parser.parseTextMessage(chatPayload)


            !chatPayload.attUrl.isNullOrEmpty() && !chatPayload.attFiletype.isNullOrEmpty() -> when {
                chatPayload.attFiletype!!.contains(CONSTANT_TYPE_IMAGE) -> parser.parseMedia(
                    chatPayload, Chat.Type.IMAGE
                )

                chatPayload.attFiletype!!.contains(CONSTANT_TYPE_VIDEO) -> parser.parseMedia(
                    chatPayload, Chat.Type.VIDEO
                )

                chatPayload.attFiletype!!.contains(CONSTANT_TYPE_AUDIO) -> parser.parseMedia(
                    chatPayload, Chat.Type.AUDIO
                )

                else -> parser.parseMedia(chatPayload, Chat.Type.DOCUMENT)
            }

            else -> null
        }

        EventBus.getDefault().post(
            ChatEvent(
                chat = chat, type = ChatEvent.Type.INCOMING, status = ChatEvent.Status.INCOMING
            )
        )

        Timber.i("Incoming chat : ${chat.toString()}.")
    }

    private var count : Int = 4

    private fun sendTriggerMenu() {

        if (this.sessionId.isEmpty() && count > 0) {
            Thread.sleep(3_000)
            sendTriggerMenu()
            count--
        }

        if (dolphinCore.showTriggerMenu) {
            if (!dolphinCore.triggerMenu.isNullOrEmpty()) {
                sendChat(buildChatPayload(dolphinCore.triggerMenu, true))
            }
        }
    }

    fun sendMessage(message: String) {
        sendChat(buildChatPayload(message, false))
    }


    private fun buildChatPayload(message: String, triggerMenu : Boolean = false): ChatPayload {
        val result = ChatPayload(
            message = message,
            messageHash = message.generateMD5(),
            sessionId = sessionId,
            token = sessionToken,
//            customVariables = dolphinProfile.customVariableJsonArray.toString()
        )

        if (!triggerMenu) {
            EventBus.getDefault().post(ChatEvent("", generateOutgoingChatText(result), ChatEvent.Status.INCOMING, ChatEvent.Type.OUTGOING))
        }

        return result

    }

    private fun generateOutgoingChatText(message: ChatPayload): Chat? {
        val transactionId = message.transactionId?.takeIf { it.isNotEmpty() } ?: return null

        val timestamp = Calendar.getInstance().apply { timeInMillis = transactionId.toLong() }.time

        return Chat(
            id = transactionId,
            answer = false,
            text = message.message,
            type = Chat.Type.TEXT,
            createdAt = timestamp,
            state = Chat.State.SENDING
        )
    }

    private fun sendChat(chatPayload: ChatPayload) {
        if (dolphinAccessToken.isTokenExpired()) {
            getAccessToken()
            sendChat(chatPayload)
        }

        val encryptedChatPayload: ChatPayload = DolphinMessageChiper.encryptMessage(
            chatPayload,
            CryptoHelper.generateCipherKey(dolphinCore.clientSecret, dolphinAccessToken.accessToken!!)
        )

        val gson : Gson = GsonBuilder().disableHtmlEscaping().create()
        val encryptedChatPayloadJsonString = gson.toJson(encryptedChatPayload)

        val headers = mutableListOf(
            StompHeader(StompHeader.DESTINATION, "/app/wmessage"),
            StompHeader(CONSTANT_ACCESS_TOKEN, dolphinAccessToken.accessToken.orEmpty())
        )
        val stompMessage = StompMessage(StompCommand.SEND, headers, encryptedChatPayloadJsonString)

        if (!chatPayload.transactionId.isNullOrEmpty()) {
            Timber.logThis().d("transaction id : ${chatPayload.transactionId}")

            headers.add(StompHeader(CONSTANT_TRANSACTION, chatPayload.transactionId))


            compositeDisposable.add(stompClient.send(stompMessage).compose(applySchedulers())
                .subscribe(
                    this::getQueue
                ) { error ->
                    EventBus.getDefault().post(
                        ChatEvent(
                            chatId = chatPayload.transactionId.orEmpty(),
                            status = ChatEvent.Status.MESSAGE_SEND_FAILED,
                            type = ChatEvent.Type.OUTGOING
                        )
                    )
                    TimberHelper.logThis().e(error, error.localizedMessage)
                })
        } else {
            compositeDisposable.add(stompClient.send(stompMessage).compose(applySchedulers())
                .subscribe(
                    this::getQueue
                ) { error -> TimberHelper.logThis().e(error, "Failed to send STOMP echo") })
        }
    }

    fun sendFile(file: File, type: Chat.Type) {
        val message: ChatPayload = buildMediaChatPayload(file, type)

        dolphinLiveChatApi
            .sendFile(
                file = file,
                type = type,
                sessionId = sessionId,
                sessionToken = sessionToken,
                accessToken = dolphinAccessToken.accessToken.orEmpty()
            )
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
//                { response ->
//                    val responseString: String = response.string()
//                    val bucketLink: ByteArray = Base64.decodeBase64(responseString)
//                    val `object` = JSONObject(String(bucketLink))
//                    message.setAttFilepath(`object`.getString("filepath"))
//                    message.setAttFilename(`object`.getString("filename"))
//                    message.setAttFiletype(`object`.getString("filetype"))
//                    message.setAttUrl(getAttachmentByUrl(`object`))
//                    sendEvent(message)
//                }, { t ->
//                    EventBus.getDefault().post(
//                        DolphinChatEvent(
//                            message.getTransactionId(),
//                            DolphinChatEvent.Type.OUTGOING,
//                            DolphinChatEvent.Status.MESSAGE_SEND_FAILED
//                        )
//                    )
//                    Timber.tag("RESPONSE FILE ERROR").e(t, t.getLocalizedMessage())
//                }
            );
    }

    private fun onSendFile(response: String, chatPayload: ChatPayload) {
        val bucketLink = Base64.getDecoder().decode(response)
        val jsonObject = JSONObject(String(bucketLink))

        val chatPayloadNew = chatPayload.copy(
            attFilepath = jsonObject.getString("filepath"),
            attFilename = jsonObject.getString("filename"),
            attFiletype = jsonObject.getString("filetype"),
            attUrl = getAttachmentByUrl(jsonObject)
        )

        sendChat(chatPayloadNew)
    }

    private fun getAttachmentByUrl(`object`: JSONObject): String {
        var type = `object`.getString("filetype")
        val filename = `object`.getString("filename")
        type =
            if (type.startsWith(CONSTANT_TYPE_IMAGE)) CONSTANT_TYPE_IMAGE
            else if (type.startsWith(CONSTANT_TYPE_AUDIO)) CONSTANT_TYPE_AUDIO
            else if (type.startsWith(CONSTANT_TYPE_VIDEO)) CONSTANT_TYPE_VIDEO
            else CONSTANT_TYPE_DOCUMENT

        return java.lang.String.format(
            "%s/webchat/in/%s/%s",
            dolphinCore.channelUrl,
            type,
            filename
        )
    }


    private fun buildMediaChatPayload(file : File, type : Chat.Type): ChatPayload {
        val result = ChatPayload(
            attUrl = file.absolutePath,
            outbound = false,
            sessionId = sessionId,
            token = sessionToken,
            customVariables = dolphinProfile.customVariableJsonArray.toString()
        )

        val parser: ChatParser =
            ChatParserImpl(dolphinCore, dolphinAccessToken)

        return result

    }

    fun dispose() {
        stompClient.disconnect()
        compositeDisposable.dispose();
    }

}