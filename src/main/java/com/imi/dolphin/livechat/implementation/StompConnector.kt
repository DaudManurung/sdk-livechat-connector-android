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
import com.imi.dolphin.livechat.model.DolphinAgent
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import com.imi.dolphin.livechat.model.QuickReply
import com.imi.dolphin.livechat.model.event.ChatEvent
import com.imi.dolphin.livechat.model.event.ChatHistoryEvent
import com.imi.dolphin.livechat.model.event.ConnectEvent
import com.imi.dolphin.livechat.model.event.HandoverEvent
import com.imi.dolphin.livechat.model.event.QueueEvent
import com.imi.dolphin.livechat.model.event.Status
import com.imi.dolphin.livechat.model.event.SummaryDocumentDeleteEvent
import com.imi.dolphin.livechat.model.event.SummaryDocumentListEvent
import com.imi.dolphin.livechat.model.event.SummaryDocumentUploadEvent
import com.imi.dolphin.livechat.service.DolphinLiveChatApi
import com.imi.dolphin.livechat.service.DolphinLiveChatApiImpl
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.disposables.Disposable
import io.reactivex.rxjava3.schedulers.Schedulers
import okhttp3.ResponseBody
import org.greenrobot.eventbus.EventBus
import org.json.JSONObject
import timber.log.Timber
import ua.naiksoftware.stomp.Stomp
import ua.naiksoftware.stomp.StompClient
import ua.naiksoftware.stomp.dto.LifecycleEvent
import ua.naiksoftware.stomp.dto.StompCommand
import ua.naiksoftware.stomp.dto.StompHeader
import ua.naiksoftware.stomp.dto.StompMessage
import android.content.Context
import com.imi.dolphin.livechat.service.SharedPreferencesService
import java.io.File
import java.time.LocalDateTime
import java.util.Base64
import java.util.Calendar
import java.util.UUID

internal class StompConnector(
    private val dolphinCore: DolphinCore,
    private val dolphinProfile: DolphinProfile,
    private val context: Context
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
    private val sharedPreferencesService: SharedPreferencesService = SharedPreferencesService(context)

    private var dolphinAccessToken: DolphinAccessToken = DolphinAccessToken()
    private val dolphinLiveChatApi: DolphinLiveChatApi = DolphinLiveChatApiImpl(dolphinCore)

    // Tipe konkret (bukan interface ChatHistoryParser) supaya field `dolphinCore` di BaseChatParser
    // bisa diakses & disinkronkan ulang saat trigger menu di-override lewat setTriggerMenu().
    private val chatHistoryParser: ChatHistoryParserImpl =
        ChatHistoryParserImpl(dolphinCore, dolphinAccessToken)

    private lateinit var stompClient: StompClient
    private var sessionId: String = ""
    private var sessionToken: String = AuthHelper.generateBasicToken(dolphinCore)
    private var sessionUid: String = ""
    var expiredDate = LocalDateTime.now()

    // State trigger menu yang aktif untuk sesi ini. Defaultnya diambil dari DolphinCore
    // (konfigurasi awal SDK), tapi bisa di-override oleh aplikasi lewat setTriggerMenu()
    // SEBELUM connect() dipanggil — mirip pola `Chat.triggerMenu = menuValue` di web saat
    // icon chat diklik dengan menu tertentu.
    private var currentTriggerMenu: String? = dolphinCore.triggerMenu
    private var currentShowTriggerMenu: Boolean = dolphinCore.showTriggerMenu

    // Menyimpan status handover terkini: apakah sesi ini sedang ditangani agent manusia.
    // Dipakai buat detect TRANSISI (bot->agent / agent->bot) supaya HandoverEvent cuma
    // di-post sekali per transisi, bukan berulang di tiap pesan. Lihat checkAndEmitHandover().
    private var handedOverToAgent: Boolean = false

    private fun disconnect() {
        compositeDisposable.dispose()
        stompClient.takeIf { it.isConnected }?.run {
            disconnect()
        }
        resetCompositeDisposable()
        // Sesi baru selalu dianggap mulai dari bot lagi, biar handover ke-detect ulang
        // dengan benar kalau user connect() lagi (bukan ke-carry dari sesi sebelumnya).
        handedOverToAgent = false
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
        // Kalau multiSession = false atau null, generate UID lokal saja
        // tidak perlu hit server /uid
        if (dolphinCore.multiSession != true) {
            sessionUid = getOrGenerateLocalUid()
            dolphinProfile.uid = sessionUid
            connect()
            return
        }

        // Kalau multiSession = true, hit server /uid
        val generatedUid = getOrGenerateLocalUid()
        compositeDisposable.add(
            dolphinLiveChatApi.getUid(
                dolphinProfile.username,
                dolphinProfile.phoneNumber,
                dolphinProfile.email,
                dolphinProfile.customerId.orEmpty(),
                generatedUid
            ).observeOn(AndroidSchedulers.mainThread())
                .subscribe({ data ->
                    sessionUid = if (data.isNotEmpty()) data else generatedUid
                    dolphinProfile.uid = sessionUid
                    connect()
                }, { error ->
                    // Fallback ke local UID kalau server error
                    sessionUid = generatedUid
                    dolphinProfile.uid = sessionUid
                    connect()
                })
        )
    }

    private fun getOrGenerateLocalUid(): String {
        val savedUid = sharedPreferencesService.getStringValueFromSharedPreferences("uid", null)
        if (!savedUid.isNullOrEmpty()) return savedUid

        val newUid = UUID.randomUUID().toString()
        sharedPreferencesService.writeStringValueToSharedPreferences("uid", newUid)
        return newUid
    }

    private fun connectToStomp() {
        val wsUrl = DolphinLiveChatHelper.convertHttpUrlToWsUrl(dolphinCore.channelUrl)
        val uri = "$wsUrl$WEBCHAT_WEBSOCKET_ENDPOINT${dolphinAccessToken.accessToken}"
        Timber.d("Connecting to: $uri")
        sessionToken = AuthHelper.generatePlainToken(dolphinProfile)

        stompClient = Stomp.over(Stomp.ConnectionProvider.OKHTTP, uri)
            .withClientHeartbeat(25000)
            .withServerHeartbeat(25000)

        compositeDisposable.add(subscribeToLifeCycleStomp())
        compositeDisposable.add(subscribeToMessageStomp())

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
            StompHeader(CONSTANT_TOKEN, sessionToken),
            StompHeader("multiSession", (dolphinCore.multiSession == true).toString())
        )
    }

    private fun getAccessToken() {
        compositeDisposable.add(
            dolphinLiveChatApi.getAccessToken().observeOn(AndroidSchedulers.mainThread())
                .subscribe({ data ->
                    dolphinAccessToken = data
                    expiredDate = LocalDateTime.now().plusSeconds(dolphinAccessToken.expiresIn ?: 10)
                    refreshAccessToken()
                }, { error ->
                    Timber.logThis().e(error)
                    EventBus.getDefault().post(ConnectEvent(error.message, ConnectEvent.Status.FAILED))
                })
        )
    }

    private fun refreshAccessToken() {
        compositeDisposable.add(
            dolphinLiveChatApi.getAccessToken(dolphinAccessToken.refreshToken)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ data ->
                    dolphinAccessToken = data
                    expiredDate = LocalDateTime.now().plusSeconds(dolphinAccessToken.expiresIn ?: 10)
                    connect()
                }, { error ->
                    Timber.logThis().e(error)
                    EventBus.getDefault().post(ConnectEvent(error.message, ConnectEvent.Status.FAILED))
                })
        )
    }

    private fun subscribeToLifeCycleStomp(): Disposable {
        return stompClient.lifecycle()
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .onBackpressureDrop { dropped -> Timber.w("Dropped STOMP lifecycle event: $dropped") }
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
                EventBus.getDefault().post(ConnectEvent(message, ConnectEvent.Status.FAILED))
            }
            LifecycleEvent.Type.CLOSED -> {
                Timber.logThis().i("STOMP connection closed.")
                EventBus.getDefault().post(ConnectEvent(status = ConnectEvent.Status.CLOSE))
            }
            LifecycleEvent.Type.FAILED_SERVER_HEARTBEAT -> {
                val message = "STOMP failed server heartbeat..."
                Timber.logThis().i(message)
                EventBus.getDefault().post(ConnectEvent(message, ConnectEvent.Status.FAILED))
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
                            ChatHistoryEvent(Status.SUCCESS, chatList = conversation, message = null)
                        )
                        Timber.i(conversation.toString())
                    }, { error -> TimberHelper.logThis().e(error, error.localizedMessage) }),
            )
        }
    }

    private fun subscribeToMessageStomp(): Disposable {
        val headers = mutableListOf(StompHeader(CONSTANT_ACCESS_TOKEN, dolphinAccessToken.accessToken))

        return stompClient.topic("$TOPIC_MESSAGE_ENDPOINT$sessionToken", headers)
            .onBackpressureBuffer()
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .onBackpressureDrop { dropped -> Timber.w("Dropped STOMP lifecycle event: $dropped") }
            .subscribe(
                { stompMessage -> onReceiveMessageStomp(stompMessage) },
                { error ->
                    Timber.e(error, error.message)
                    EventBus.getDefault().post(ConnectEvent(error.message, ConnectEvent.Status.FAILED))
                })
    }

    private fun onReceiveMessageStomp(stompMessage: StompMessage) {
        requireNotNull(dolphinAccessToken.accessToken)

        val chatPayloadEncrypted = Gson().fromJson(stompMessage.payload, ChatPayload::class.java)

        val key: String = when (dolphinCore.multiSession) {
            true -> dolphinCore.basicToken
            else -> dolphinAccessToken.accessToken.orEmpty()
        }

        val chatPayload: ChatPayload = DolphinMessageChiper.decryptMessage(
            chatPayloadEncrypted, CryptoHelper.generateCipherKey(dolphinCore.clientSecret, key)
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

        return stompClient.topic("$TOPIC_ACK_ENDPOINT${dolphinAccessToken.accessToken}", headers)
            .onBackpressureBuffer()
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .onBackpressureDrop { dropped -> Timber.w("Dropped STOMP lifecycle event: $dropped") }
            .subscribe(
                { stompMessage -> onReceiveAckStomp(stompMessage) },
                { error ->
                    Timber.e(error, error.message)
                    EventBus.getDefault().post(ConnectEvent(error.message, ConnectEvent.Status.FAILED))
                },
            )
    }

    private fun onReceiveAckStomp(stompMessage: StompMessage) {
        EventBus.getDefault().post(
            ChatEvent(chatId = stompMessage.payload, status = ChatEvent.Status.MESSAGE_SENT, type = ChatEvent.Type.OUTGOING)
        )
    }

    private fun processReceiveMessageStomp(chatPayload: ChatPayload) {
        when (chatPayload.event) {
            ChatPayload.DISCONNECT -> Timber.logThis().i("Connection disconnect.")
            ChatPayload.READ -> chatPayload.transactionId?.let {
                EventBus.getDefault().post(ChatEvent(it, null, ChatEvent.Status.MESSAGE_READ, ChatEvent.Type.OUTGOING))
                Timber.i("Incoming event : Agent read.")
            }
            ChatPayload.TYPING -> chatPayload.transactionId?.let {
                EventBus.getDefault().post(ChatEvent(it, null, ChatEvent.Status.AGENT_TYPING, ChatEvent.Type.INCOMING))
                Timber.i("Incoming event : Agent typing...")
            }
            else -> processIncomingChat(chatPayload)
        }
    }

    private fun processIncomingChat(chatPayload: ChatPayload) {
        val parser: ChatParser = ChatParserImpl(dolphinCore, dolphinAccessToken)

        val chat: Chat? = when {
            chatPayload.message?.matches(REGEX_QUICK_REPLY) == true -> parser.parseQuickReply(chatPayload)
            chatPayload.message?.matches(REGEX_BUTTON) == true -> parser.parseButtonCarousel(chatPayload)
            !chatPayload.message.isNullOrEmpty() -> parser.parseTextMessage(chatPayload)
            !chatPayload.attUrl.isNullOrEmpty() && !chatPayload.attFiletype.isNullOrEmpty() -> when {
                chatPayload.attFiletype!!.contains(CONSTANT_TYPE_IMAGE) -> parser.parseMedia(chatPayload, Chat.Type.IMAGE)
                chatPayload.attFiletype!!.contains(CONSTANT_TYPE_VIDEO) -> parser.parseMedia(chatPayload, Chat.Type.VIDEO)
                chatPayload.attFiletype!!.contains(CONSTANT_TYPE_AUDIO) -> parser.parseMedia(chatPayload, Chat.Type.AUDIO)
                else -> parser.parseMedia(chatPayload, Chat.Type.DOCUMENT)
            }
            else -> null
        }

        // === FIX STREAMING ===
        // Server ngirim beberapa payload utk transactionId yang SAMA saat AI generate jawaban.
        // messageType nentuin fase-nya: chunk pertama, chunk lanjutan, atau chunk terakhir (final).
        // chat.id udah == transactionId (di-set parseTextMessage), jadi app bisa update
        // bubble yang sama, bukan bikin bubble baru tiap chunk masuk.
        chat?.state = when (chatPayload.messageType) {
            ChatPayload.MESSAGE_TYPE_STREAMING_FIRST -> Chat.State.STREAMING_FIRST
            ChatPayload.MESSAGE_TYPE_STREAMING -> Chat.State.STREAMING
            ChatPayload.MESSAGE_TYPE_GENERATED -> Chat.State.GENERATED
            else -> chat?.state
        }

        EventBus.getDefault().post(ChatEvent(chat = chat, type = ChatEvent.Type.INCOMING, status = ChatEvent.Status.INCOMING))
        Timber.i("Incoming chat : ${chat.toString()}. messageType=${chatPayload.messageType}, state=${chat?.state}")

        chat?.dolphinAgent?.let { agent -> checkAndEmitHandover(agent, chatPayload.transactionId) }
    }

    /**
     * Bandingkan status agent pesan yang baru masuk dengan status sesi saat ini.
     * Kalau ada perubahan (bot->agent atau agent->bot), post HandoverEvent SEKALI
     * dan update state `handedOverToAgent`. Kalau statusnya sama seperti sebelumnya
     * (mis. masih sama-sama ditangani agent yang sama), tidak akan post apa pun lagi.
     */
    private fun checkAndEmitHandover(agent: DolphinAgent, transactionId: String?) {
        if (agent.isHumanAgent && !handedOverToAgent) {
            handedOverToAgent = true
            Timber.i("Handover terjadi: sesi dialihkan ke agent manusia (${agent.name})")
            EventBus.getDefault().post(
                HandoverEvent(
                    toHumanAgent = true,
                    agentName = agent.name,
                    agentAvatar = agent.avatar,
                    transactionId = transactionId
                )
            )
        } else if (!agent.isHumanAgent && handedOverToAgent) {
            handedOverToAgent = false
            Timber.i("Handover selesai: sesi kembali ditangani bot")
            EventBus.getDefault().post(HandoverEvent(toHumanAgent = false, transactionId = transactionId))
        }
    }

    /** Query status handover terkini tanpa perlu nunggu HandoverEvent berikutnya. */
    fun isHandedOverToAgent(): Boolean = handedOverToAgent

    private var count: Int = 4

    private fun sendTriggerMenu() {
        if (this.sessionId.isEmpty() && count > 0) {
            Thread.sleep(3_000)
            sendTriggerMenu()
            count--
        }

        if (currentShowTriggerMenu) {
            if (!currentTriggerMenu.isNullOrEmpty()) {
                sendChat(buildChatPayload(currentTriggerMenu!!, true))
            }
        }
    }

    /**
     * Override trigger menu untuk sesi yang akan datang. Panggil ini SEBELUM connect().
     * Setelah sessionId terbentuk, sendTriggerMenu() sudah otomatis terpanggil di
     * onReceiveMessageStomp(), jadi mengubah nilai ini di tengah sesi tidak akan
     * mengirim ulang trigger menu untuk sesi yang sedang berjalan.
     *
     * @param menu teks menu/topik yang mau dikirim otomatis begitu chat connect,
     *             sama seperti `Chat.triggerMenu` di web.
     * @param showTriggerMenu default true karena kalau aplikasi memanggil ini,
     *             maksudnya memang ingin trigger menu aktif.
     */
    fun setTriggerMenu(menu: String, showTriggerMenu: Boolean = true) {
        if (sessionId.isNotEmpty()) {
            Timber.w(
                "setTriggerMenu dipanggil setelah sesi sudah terbentuk (sessionId sudah ada). " +
                        "Trigger menu tidak akan otomatis terkirim untuk sesi yang sedang berjalan — " +
                        "panggil setTriggerMenu() SEBELUM connect()."
            )
        }

        currentTriggerMenu = menu
        currentShowTriggerMenu = showTriggerMenu

        // Sinkronkan juga ke chatHistoryParser supaya saat history lama di-render,
        // pesan trigger menu ini tetap konsisten difilter/ditampilkan sesuai showTriggerMenu.
        chatHistoryParser.dolphinCore = chatHistoryParser.dolphinCore.copy(
            triggerMenu = menu,
            showTriggerMenu = showTriggerMenu
        )

        Timber.d("Trigger menu di-set: menu=\"$menu\", showTriggerMenu=$showTriggerMenu")
    }

    fun sendMessage(message: String) {
        sendChat(buildChatPayload(message, false))
    }

    /**
     * Kirim reaction bar (👍/👎) yang didapat dari QuickReply.reactionType.
     * Payload asli (mis. "{like-survey:xxxx}") tetap yang dikirim ke server (server yang
     * butuh format itu), tapi bubble outgoing yang ditampilkan ke user pakai emoji
     * (👍/👎), bukan payload mentahnya — mirip cara history merender reaction jadi emoji.
     */
    fun sendReaction(quickReply: QuickReply) {
        val displayText = chatHistoryParser.reactionEmoji(quickReply.reactionType) ?: quickReply.label
        sendChat(buildChatPayload(quickReply.value, false, displayText))
    }

    private fun buildChatPayload(message: String, triggerMenu: Boolean = false, displayText: String? = null): ChatPayload {
        val result = ChatPayload(
            message = message,
            messageHash = message.generateMD5(),
            sessionId = sessionId,
            token = sessionToken,
        )

        if (!triggerMenu) {
            EventBus.getDefault().post(
                ChatEvent("", generateOutgoingChatText(result, displayText), ChatEvent.Status.INCOMING, ChatEvent.Type.OUTGOING)
            )
        }

        return result
    }

    private fun generateOutgoingChatText(message: ChatPayload, displayText: String? = null): Chat? {
        val transactionId = message.transactionId?.takeIf { it.isNotEmpty() } ?: return null
        val timestamp = Calendar.getInstance().apply { timeInMillis = transactionId.toLong() }.time

        return Chat(
            id = transactionId,
            answer = false,
            text = displayText ?: message.message,
            type = Chat.Type.TEXT,
            createdAt = timestamp,
            state = Chat.State.SENDING
        )
    }

    private fun sendChat(chatPayload: ChatPayload) {
        val disposable = executeWithValidToken { accessToken ->
            val encryptedChatPayload: ChatPayload = DolphinMessageChiper.encryptMessage(
                chatPayload,
                CryptoHelper.generateCipherKey(dolphinCore.clientSecret, accessToken)
            )

            val gson: Gson = GsonBuilder().disableHtmlEscaping().create()
            val encryptedChatPayloadJsonString = gson.toJson(encryptedChatPayload)

            val headers = mutableListOf(
                StompHeader(StompHeader.DESTINATION, "/app/wmessage"),
                StompHeader(CONSTANT_ACCESS_TOKEN, accessToken)
            )

            val stompMessage = StompMessage(StompCommand.SEND, headers, encryptedChatPayloadJsonString)

            if (!chatPayload.transactionId.isNullOrEmpty()) {
                Timber.logThis().d("transaction id : ${chatPayload.transactionId}")
                headers.add(StompHeader(CONSTANT_TRANSACTION, chatPayload.transactionId))
            }

            return@executeWithValidToken stompClient.send(stompMessage)
                .compose(applySchedulers()).toSingleDefault(Unit)
        }

        compositeDisposable.add(
            disposable.subscribe(
                { EventBus.getDefault().post(ChatEvent(chatPayload.transactionId, null, ChatEvent.Status.MESSAGE_SENT, ChatEvent.Type.OUTGOING)) },
                { error ->
                    EventBus.getDefault().post(ChatEvent(chatPayload.transactionId, null, ChatEvent.Status.MESSAGE_SEND_FAILED, ChatEvent.Type.OUTGOING))
                    Timber.e(error)
                },
            )
        )
    }

    fun sendFile(file: File, type: Chat.Type) {
        val chatPayload: ChatPayload = buildMediaChatPayload(file, type)
        val disposable = executeWithValidToken { accessToken ->
            dolphinLiveChatApi.sendFile(
                file = file,
                type = type,
                sessionId = sessionId,
                sessionToken = sessionToken,
                accessToken = dolphinAccessToken.accessToken ?: accessToken
            ).observeOn(AndroidSchedulers.mainThread())
        }

        compositeDisposable.add(
            disposable.subscribe(
                { response -> onSendFile(response, chatPayload) },
                { error ->
                    EventBus.getDefault().post(ChatEvent(chatPayload.transactionId, null, ChatEvent.Status.MESSAGE_SEND_FAILED, ChatEvent.Type.OUTGOING))
                    Timber.e(error)
                },
            ),
        )
    }

    fun cancelStreaming(transactionId: String) {
        val disposable = executeWithValidToken { accessToken ->
            dolphinLiveChatApi.cancelGenerating(
                transactionId = transactionId,
                sessionId = sessionId,
                sessionToken = sessionToken,
                accessToken = dolphinAccessToken.accessToken ?: accessToken
            ).observeOn(AndroidSchedulers.mainThread())
        }

        compositeDisposable.add(
            disposable.subscribe(
                {
                    Timber.d("Streaming cancelled for transactionId: $transactionId")
                    // Server biasanya balas GENERATED lewat STOMP setelah cancel diproses,
                    // yang otomatis nge-freeze bubble ini di processIncomingChat().
                    // Kalau server TIDAK ngirim event penutup, tandain selesai secara lokal juga:
                    EventBus.getDefault().post(
                        ChatEvent(
                            chatId = transactionId,
                            chat = Chat(id = transactionId, state = Chat.State.GENERATED),
                            status = ChatEvent.Status.INCOMING,
                            type = ChatEvent.Type.INCOMING
                        )
                    )
                },
                { error -> Timber.e(error, "Failed to cancel streaming for transactionId: $transactionId") },
            )
        )
    }

    // --- Document Library / Summary Document ---

    /**
     * Load daftar dokumen di Document Library, hasilnya dikirim lewat SummaryDocumentListEvent.
     * @param page halaman ke berapa (mulai dari 1, bukan 0 — konversi ke offset dilakukan di sini)
     * @param size jumlah item per halaman, default dari DolphinCore.summaryDocumentSizeList
     * @param search kata kunci pencarian, kosongkan kalau tidak perlu filter
     * @param showUserDocs true = ikut tampilkan dokumen yang di-upload user ini juga
     */
    fun getSummaryDocumentList(
        page: Int = 1,
        size: Int = dolphinCore.summaryDocumentSizeList,
        search: String = "",
        showUserDocs: Boolean = true,
    ) {
        val socialId = resolveSummaryDocumentSocialId()
        val disposable = executeWithValidToken { accessToken ->
            dolphinLiveChatApi.getSummaryDocumentList(
                token = sessionToken,
                accessToken = dolphinAccessToken.accessToken ?: accessToken,
                contactId = socialId,
                page = (page - 1) * size,
                size = size,
                showUserDocs = showUserDocs,
                search = search,
            ).observeOn(AndroidSchedulers.mainThread())
        }

        compositeDisposable.add(
            disposable.subscribe(
                { result ->
                    EventBus.getDefault().post(
                        SummaryDocumentListEvent(Status.SUCCESS, result.documents, result.totalResults)
                    )
                },
                { error ->
                    Timber.e(error, "Gagal load Document Library list")
                    EventBus.getDefault().post(SummaryDocumentListEvent(Status.FAILED, message = error.localizedMessage))
                },
            )
        )
    }

    /** Upload dokumen baru ke Document Library. Hasilnya dikirim lewat SummaryDocumentUploadEvent. */
    fun uploadSummaryDocument(file: File) {
        val socialId = resolveSummaryDocumentSocialId()
        val disposable = executeWithValidToken { accessToken ->
            dolphinLiveChatApi.uploadSummaryDocument(
                file = file,
                token = sessionToken,
                accessToken = dolphinAccessToken.accessToken ?: accessToken,
                contactId = socialId,
            ).observeOn(AndroidSchedulers.mainThread())
        }

        compositeDisposable.add(
            disposable.subscribe(
                { EventBus.getDefault().post(SummaryDocumentUploadEvent(Status.SUCCESS)) },
                { error ->
                    Timber.e(error, "Gagal upload dokumen ke Document Library")
                    EventBus.getDefault().post(SummaryDocumentUploadEvent(Status.FAILED, error.localizedMessage))
                },
            )
        )
    }

    /** Hapus dokumen dari Document Library. Hasilnya dikirim lewat SummaryDocumentDeleteEvent. */
    fun deleteSummaryDocument(documentId: String) {
        val socialId = resolveSummaryDocumentSocialId()
        val disposable = executeWithValidToken { accessToken ->
            dolphinLiveChatApi.deleteSummaryDocument(
                token = sessionToken,
                accessToken = dolphinAccessToken.accessToken ?: accessToken,
                contactId = socialId,
                documentId = documentId,
            ).observeOn(AndroidSchedulers.mainThread())
        }

        compositeDisposable.add(
            disposable.subscribe(
                { EventBus.getDefault().post(SummaryDocumentDeleteEvent(Status.SUCCESS, documentId)) },
                { error ->
                    Timber.e(error, "Gagal hapus dokumen $documentId dari Document Library")
                    EventBus.getDefault().post(SummaryDocumentDeleteEvent(Status.FAILED, documentId, error.localizedMessage))
                },
            )
        )
    }

    /**
     * Kirim pesan "SUMMARY" utk dokumen tertentu — bot akan menjawab berdasarkan dokumen
     * itu (bukan free text biasa). Mengirim ChatPayload.documentId, mengikuti sendSummaryDocument()
     * di web. Prefix pesan otomatis pakai DolphinCore.summaryDocumentMessage kalau ada.
     */
    fun sendSummaryDocument(documentId: String, message: String) {
        val finalMessage = if (dolphinCore.summaryDocumentMessage.isNotEmpty()) {
            "${dolphinCore.summaryDocumentMessage} $message"
        } else {
            message
        }

        val chatPayload = buildChatPayload(finalMessage, false)
        chatPayload.documentId = documentId
        sendChat(chatPayload)
    }

    /**
     * Resolve identitas dipakai buat panggilan API Document Library, mengikuti logic
     * socialId di web: pakai customerId kalau ada, kalau nggak jatuh ke phone-username.
     */
    private fun resolveSummaryDocumentSocialId(): String {
        val customerId = dolphinProfile.customerId
        return if (!customerId.isNullOrEmpty()) customerId else "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
    }
    private fun onSendFile(response: ResponseBody, chatPayload: ChatPayload) {
        // Simpan body mentah dulu sebelum diproses, supaya bisa dilog kalau parsing gagal.
        // response.string() cuma bisa dibaca sekali, jadi wajib ditampung ke variabel.
        val rawResponse = try {
            response.string()
        } catch (error: Exception) {
            Timber.e(error, "Failed to read upload response body")
            EventBus.getDefault().post(
                ChatEvent(chatPayload.transactionId, null, ChatEvent.Status.MESSAGE_SEND_FAILED, ChatEvent.Type.OUTGOING, "Failed to read upload response.")
            )
            return
        }

        Timber.d("sendFile raw upload response: $rawResponse")

        try {
            val bucketLink: ByteArray = Base64.getDecoder().decode(rawResponse)
            val `object` = JSONObject(String(bucketLink))
            chatPayload.attFilepath = `object`.getString("filepath")
            chatPayload.attFilename = `object`.getString("filename")
            chatPayload.attFiletype = `object`.getString("filetype")
            chatPayload.attUrl = getAttachmentByUrl(`object`)
            chatPayload.messageHash = "${chatPayload.attFilename}${chatPayload.attFiletype}${chatPayload.attUrl}".generateMD5()
            sendChat(chatPayload)
        } catch (error: Exception) {
            // Sebelumnya cuma catch (error: JSONException), jadi kalau response bukan
            // base64 yang valid (IllegalArgumentException dari Base64.getDecoder()),
            // exception itu lolos dari catch block ini dan sendChat() tidak pernah
            // dipanggil - attachment gagal terkirim tanpa error yang terlihat sama sekali.
            Timber.e(error, "Failed to parse upload response: $rawResponse")
            EventBus.getDefault().post(
                ChatEvent(chatPayload.transactionId, null, ChatEvent.Status.MESSAGE_SEND_FAILED, ChatEvent.Type.OUTGOING, "Something went wrong while uploading the file.")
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
        return ChatPayload(
            attUrl = file.path,
            sessionId = sessionId,
            token = sessionToken,
            attFilesize = file.length(),
            attFiletype = type.name.lowercase()  // ← tambahkan ini
        )
    }

    fun dispose() {
        disconnect()
    }

    private fun <T : Any> executeWithValidToken(action: (String) -> Single<T>): Single<T> {
        return if (isTokenExpired()) {
            getAuthToken().flatMap { authToken -> action(authToken) }
        } else {
            action(dolphinAccessToken.accessToken!!)
        }
    }

    private fun getAuthToken(): Single<String> {
        return dolphinLiveChatApi.getAccessToken(dolphinAccessToken.refreshToken)
            .observeOn(AndroidSchedulers.mainThread())
            .map { response ->
                expiredDate = LocalDateTime.now().plusSeconds(response.expiresIn ?: 10)
                dolphinAccessToken = response
                response.accessToken.orEmpty()
            }
    }

    private fun isTokenExpired(): Boolean {
        return LocalDateTime.now().isAfter(expiredDate)
    }
}