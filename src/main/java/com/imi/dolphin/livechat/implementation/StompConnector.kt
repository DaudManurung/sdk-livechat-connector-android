package com.imi.dolphin.livechat.implementation

import android.content.SharedPreferences
import android.media.metrics.Event
import android.webkit.MimeTypeMap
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
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.disposables.Disposable
import io.reactivex.rxjava3.schedulers.Schedulers
import okhttp3.ResponseBody
import org.greenrobot.eventbus.EventBus
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber
import ua.naiksoftware.stomp.Stomp
import ua.naiksoftware.stomp.StompClient
import ua.naiksoftware.stomp.dto.LifecycleEvent
import ua.naiksoftware.stomp.dto.StompCommand
import ua.naiksoftware.stomp.dto.StompHeader
import ua.naiksoftware.stomp.dto.StompMessage
import java.io.File
import java.time.LocalDateTime
import java.util.Base64
import java.util.Calendar

internal class StompConnector(
    private val dolphinCore: DolphinCore,
    private val dolphinProfile: DolphinProfile
) :
    BaseChatConnector() {
    companion object {
        const val TOPIC_ACK_ENDPOINT: String = "/topic/ack-"
        const val TOPIC_MESSAGE_ENDPOINT: String = "/topic/message-"
        const val WEBCHAT_WEBSOCKET_ENDPOINT: String = "/webchat/websocket?access_token="
        val REGEX_QUICK_REPLY = Regex(".*\\{replies.*")
        val REGEX_BUTTON = Regex(".*\\{button.*")
    }

    private var compositeDisposable: CompositeDisposable = CompositeDisposable()

    private var dolphinAccessToken: DolphinAccessToken = DolphinAccessToken()
    private val dolphinLiveChatApi: DolphinLiveChatApi = DolphinLiveChatApiImpl(dolphinCore)

    private val chatHistoryParser: ChatHistoryParser =
        ChatHistoryParserImpl(dolphinCore, dolphinAccessToken)

    private lateinit var stompClient: StompClient
    private var sessionId: String = ""
    private var sessionToken: String = AuthHelper.generateBasicToken(dolphinCore)
    private var sessionUid: String = ""
    var expiredDate = LocalDateTime.now();

    private fun disconnect() {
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
        if (dolphinAccessToken.accessToken.isNullOrEmpty() || isTokenExpired()) {
            getAccessToken()
        } else {
            if (sessionUid.isNotEmpty()) {
                connectToStomp()
            } else {
                populateSessionUid()
            }

        }
    }

    private fun populateSessionUid() {
        compositeDisposable.add(
            dolphinLiveChatApi.getUid(
                dolphinProfile.username,
                dolphinProfile.phoneNumber,
                dolphinProfile.email
            ).observeOn(AndroidSchedulers.mainThread())
                .subscribe({ data ->
                    sessionUid = data
                    dolphinProfile.uid = sessionUid
                    connect()
                }, { error ->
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
        sessionToken = AuthHelper.generatePlainToken(dolphinProfile)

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
        stompClient.connect(buildStompHeader())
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
                    expiredDate =
                        LocalDateTime.now().plusSeconds(dolphinAccessToken.expiresIn ?: 10);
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
                    expiredDate =
                        LocalDateTime.now().plusSeconds(dolphinAccessToken.expiresIn ?: 10);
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
                Timber.tag("Connector").i("STOMP connected with uid: ${dolphinProfile.uid}")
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
            compositeDisposable.add(
                dolphinLiveChatApi.getQueue(
                    token = sessionToken,
                    accessToken = dolphinAccessToken.refreshToken.orEmpty(),
                    accountId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
                ).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
                    .subscribe(
                        { queue -> EventBus.getDefault().post(QueueEvent(queue)) },
                        { error -> TimberHelper.logThis().e(error, error.localizedMessage) })
            )

        }
    }

    private fun getConversation() {
        if (dolphinCore.enableChatHistory) {
            val socialId: String = dolphinProfile.phoneNumber + "-" + dolphinProfile.username
            compositeDisposable.add(
                dolphinLiveChatApi.getConversation(
                    sessionToken,
                    socialId,
                    dolphinAccessToken.accessToken.orEmpty(),
                    chatHistoryParser = chatHistoryParser,
                ).subscribeOn(Schedulers.io())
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
            .subscribe(
                { stompMessage -> onReceiveMessageStomp(stompMessage) },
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
        val key: String = when (dolphinCore.multiSession) {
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
                val sessionId = chatPayload.sessionId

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

        var chat: Chat? = when {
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

    private var count: Int = 4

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


    private fun buildChatPayload(message: String, triggerMenu: Boolean = false): ChatPayload {
        val result = ChatPayload(
            message = message,
            messageHash = message.generateMD5(),
            sessionId = sessionId,
            token = sessionToken,
//            customVariables = dolphinProfile.customVariableJsonArray.toString()
        )

        if (!triggerMenu) {
            EventBus.getDefault().post(
                ChatEvent(
                    "",
                    generateOutgoingChatText(result),
                    ChatEvent.Status.INCOMING,
                    ChatEvent.Type.OUTGOING
                )
            )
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
        val disposable = executeWithValidToken { accessToken ->
            // Encrypt the chat payload with the valid access token
            val encryptedChatPayload: ChatPayload = DolphinMessageChiper.encryptMessage(
                chatPayload,
                CryptoHelper.generateCipherKey(dolphinCore.clientSecret, accessToken)
            )

            val gson: Gson = GsonBuilder().disableHtmlEscaping().create()
            val encryptedChatPayloadJsonString = gson.toJson(encryptedChatPayload)

            // Prepare headers for Stomp message
            val headers = mutableListOf(
                StompHeader(StompHeader.DESTINATION, "/app/wmessage"),
                StompHeader(CONSTANT_ACCESS_TOKEN, accessToken)
            )

            // Create the Stomp message
            val stompMessage =
                StompMessage(StompCommand.SEND, headers, encryptedChatPayloadJsonString)

            // Add transaction id if it exists
            if (!chatPayload.transactionId.isNullOrEmpty()) {
                Timber.logThis().d("transaction id : ${chatPayload.transactionId}")
                headers.add(StompHeader(CONSTANT_TRANSACTION, chatPayload.transactionId))
            }

            // Send the message
            return@executeWithValidToken stompClient.send(stompMessage)
                .compose(applySchedulers()).toSingleDefault(Unit);
        }

        // Add the disposable to CompositeDisposable for lifecycle management
        compositeDisposable.add(
            disposable.subscribe(
                { response ->
                    EventBus.getDefault().post(
                        ChatEvent(
                            chatPayload.transactionId,
                            null,
                            ChatEvent.Status.MESSAGE_SENT,
                            ChatEvent.Type.OUTGOING
                        )
                    )
                },
                { error ->
                    EventBus.getDefault().post(
                        ChatEvent(
                            chatPayload.transactionId,
                            null,
                            ChatEvent.Status.MESSAGE_SEND_FAILED,
                            ChatEvent.Type.OUTGOING
                        )
                    )
                    Timber.e(error)
                },
            )
        )
    }


    fun sendFile(file: File, type: Chat.Type) {
        val chatPayload: ChatPayload = buildMediaChatPayload(file, type)
        val disposable = executeWithValidToken { accessToken ->

            dolphinLiveChatApi
                .sendFile(
                    file = file,
                    type = type,
                    sessionId = sessionId,
                    sessionToken = sessionToken,
                    accessToken = dolphinAccessToken.accessToken ?: accessToken
                ).observeOn(AndroidSchedulers.mainThread());
        }


        compositeDisposable.add(
            disposable.subscribe(
                { response ->
                    onSendFile(response, chatPayload)
                },
                { error ->
                    EventBus.getDefault().post(
                        ChatEvent(
                            chatPayload.transactionId,
                            null,
                            ChatEvent.Status.MESSAGE_SEND_FAILED,
                            ChatEvent.Type.OUTGOING
                        )
                    )
                    Timber.e(error)
                },
            ),
        )

    }

    private fun onSendFile(response: ResponseBody, chatPayload: ChatPayload) {
        try {
            val bucketLink: ByteArray = Base64.getDecoder().decode(response.string())
            val `object` = JSONObject(String(bucketLink))
            chatPayload.attFilepath = `object`.getString("filepath")
            chatPayload.attFilename = `object`.getString("filename")
            chatPayload.attFiletype = `object`.getString("filetype")
            chatPayload.attUrl = getAttachmentByUrl(`object`)

            chatPayload.messageHash =
                "${chatPayload.attFilename}${chatPayload.attFiletype}${chatPayload.attUrl}".generateMD5()

            sendChat(chatPayload)
        } catch (error: JSONException) {
            Timber.e(error)
            EventBus.getDefault().post(
                ChatEvent(
                    errorMessage = "Something went wrong while uploading the file.",
                    status = ChatEvent.Status.MESSAGE_SEND_FAILED,
                    type = ChatEvent.Type.OUTGOING,
                )
            )
        }
    }

    private fun getAttachmentByUrl(obj: JSONObject): String {
        val type = when {
            obj.getString("filetype").startsWith(CONSTANT_TYPE_IMAGE) -> CONSTANT_TYPE_IMAGE
            obj.getString("filetype").startsWith(CONSTANT_TYPE_AUDIO) -> CONSTANT_TYPE_AUDIO
            obj.getString("filetype").startsWith(CONSTANT_TYPE_VIDEO) -> CONSTANT_TYPE_VIDEO
            else -> CONSTANT_TYPE_DOCUMENT
        }

        val filename = obj.getString("filename")

        return "%s/webchat/in/%s/%s".format(dolphinCore.channelUrl, type, filename)
    }


    private fun buildMediaChatPayload(file: File, type: Chat.Type): ChatPayload {
        val result = ChatPayload(
            attUrl = file.path,
            sessionId = sessionId,
            token = sessionToken,
            attFilesize = file.length(),
        )

        return result
    }

    fun dispose() {
        disconnect()
    }

    private fun <T : Any> executeWithValidToken(action: (String) -> Single<T>): Single<T> {
        return if (isTokenExpired()) {

            getAuthToken()
                .flatMap { authToken ->
                    action(authToken)
                }
        } else {
            // Token is valid, directly execute the action
            action(dolphinAccessToken.accessToken!!)
        }
    }

    private fun getAuthToken(): Single<String> {

        return dolphinLiveChatApi.getAccessToken(dolphinAccessToken.refreshToken)
            .observeOn(AndroidSchedulers.mainThread())
            .map { response ->
                expiredDate = LocalDateTime.now().plusSeconds(response.expiresIn ?: 10)
                dolphinAccessToken = response;
                response.accessToken.orEmpty()
            }
    }


    private fun isTokenExpired(): Boolean {
        return LocalDateTime.now().isAfter(expiredDate);
    }

}