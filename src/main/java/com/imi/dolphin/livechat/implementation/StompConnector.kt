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
import com.imi.dolphin.livechat.model.GenerativeRatingType
import com.imi.dolphin.livechat.model.HistoryItem
import com.imi.dolphin.livechat.model.QuickReply
import com.imi.dolphin.livechat.model.event.ChatEvent
import com.imi.dolphin.livechat.model.event.ChatHistoryEvent
import com.imi.dolphin.livechat.model.event.ConnectEvent
import com.imi.dolphin.livechat.model.event.GenerativeRatingEvent
import com.imi.dolphin.livechat.model.event.HandoverEvent
import com.imi.dolphin.livechat.model.event.HistoryDeleteEvent
import com.imi.dolphin.livechat.model.event.HistoryListEvent
import com.imi.dolphin.livechat.model.event.NewChatEvent
import com.imi.dolphin.livechat.model.event.QueueEvent
import com.imi.dolphin.livechat.model.event.RatingSubmittedEvent
import com.imi.dolphin.livechat.model.event.Status
import com.imi.dolphin.livechat.model.event.FavoriteToggleEvent
import com.imi.dolphin.livechat.model.FileValidationResult
import com.imi.dolphin.livechat.service.DolphinLiveChatApi
import com.imi.dolphin.livechat.service.DolphinLiveChatApiImpl
import com.imi.dolphin.livechat.helper.FileValidationHelper
import com.imi.dolphin.livechat.model.event.FileValidationEvent
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Flowable
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.disposables.Disposable
import io.reactivex.rxjava3.schedulers.Schedulers
import okhttp3.ResponseBody
import org.greenrobot.eventbus.EventBus
import org.json.JSONObject
import retrofit2.adapter.rxjava3.HttpException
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
import java.util.concurrent.TimeUnit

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

    // Custom setter: sync ke chatHistoryParser tiap kali di-reassign (getAccessToken/
    // refreshAccessToken/getAuthToken), soalnya chatHistoryParser cuma nyimpen reference
    // dari saat construct (line di bawah) - reassign var ini doang gak nembus ke sana.
    // Sebelumnya ini yang bikin mediaLink attachment (gambar/video/dll) di history selalu
    // ke-generate dengan "?access_token=null" karena chatHistoryParser kepegang instance
    // awal (accessToken masih null) selamanya.
    private var dolphinAccessToken: DolphinAccessToken = DolphinAccessToken()
        set(value) {
            field = value
            chatHistoryParser.dolphinAccessToken = value
        }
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

    // Cegah fetch generative chatId dobel untuk transactionId yang sama (mis. GENERATED
    // ke-trigger lagi karena replay/retry), dan cegah retry infinite kalau chatId hasil
    // fetch ternyata masih "diklaim" transactionId lain (server belum commit record-nya).
    private val generativeFetchPending = mutableSetOf<String>()
    private val generativeChatIdByTransaction = mutableMapOf<String, String>()

    // Timer debounce per transactionId buat fallback penyelesaian stream generative
    // (lihat DolphinCore.generativeStreamIdleTimeoutMs & scheduleGenerativeStreamIdleFallback).
    private val generativeStreamIdleDisposableByTransaction = mutableMapOf<String, Disposable>()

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
        val headers = mutableListOf(
            StompHeader(CONSTANT_UID, sessionUid),
            StompHeader(CONSTANT_CUSTOMER_ID, dolphinProfile.customerId.orEmpty()),
            StompHeader(CONSTANT_NAME, dolphinProfile.username),
            StompHeader(CONSTANT_EMAIL, dolphinProfile.email),
            StompHeader(CONSTANT_PHONE, dolphinProfile.phoneNumber),
            StompHeader(CONSTANT_ACCESS_TOKEN, dolphinAccessToken.accessToken),
            StompHeader(CONSTANT_TOKEN, sessionToken),
            StompHeader("multiSession", (dolphinCore.multiSession == true).toString())
        )
        dolphinCore.streamingType?.let { headers.add(StompHeader(CONSTANT_STREAMING_TYPE, it)) }
        return headers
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

    /**
     * `getQueue()`/`getConversation()` ditembak begitu client terima STOMP CONNECTED — tapi
     * server kadang belum selesai registrasi session-nya di titik itu, jadi request pertama
     * bisa balik 401 walau token/session-nya valid (murni race, bukan auth beneran gagal).
     * Retry singkat 1-2x sebelum nyerah nutup kemungkinan itu tanpa nge-mask 401 asli
     * (mis. token expired) selama-lamanya.
     */
    private fun <T : Any> Single<T>.retryOnUnauthorized(maxRetries: Int = 2, delayMs: Long = 800): Single<T> {
        return retryWhen { errors ->
            errors.zipWith(Flowable.range(1, maxRetries + 1)) { error, attempt -> error to attempt }
                .flatMap { (error, attempt) ->
                    if (error is HttpException && error.code() == 401 && attempt <= maxRetries) {
                        Flowable.timer(delayMs, TimeUnit.MILLISECONDS)
                    } else {
                        Flowable.error(error)
                    }
                }
        }
    }

    private fun getQueue() {
        if (dolphinCore.enableChatQueue) {
            compositeDisposable.add(
                dolphinLiveChatApi.getQueue(
                    token = sessionToken,
                    accessToken = dolphinAccessToken.refreshToken.orEmpty(),
                    accountId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
                ).retryOnUnauthorized()
                    .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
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
                ).retryOnUnauthorized()
                    .subscribeOn(Schedulers.io())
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

        // Trigger fetch generative chatId begitu:
// 1. State GENERATED (normal flow, server kirim chunk penutup), ATAU
// 2. sourceDocuments sudah terisi meskipun state masih STREAMING
//    (server ini tidak selalu kirim GENERATED sebagai penutup — sourceDocument
//    yang terisi adalah penanda bahwa jawaban generative sudah selesai).
        val isStreamDone = chat?.state == Chat.State.GENERATED ||
                (chat?.sourceDocuments != null && chat.sourceDocuments!!.isNotEmpty())
        val transactionId = chatPayload.transactionId
        if (isStreamDone) {
            transactionId?.let {
                generativeStreamIdleDisposableByTransaction.remove(it)?.dispose()
                fetchGenerativeChatId(it)
            }
        } else if (
            dolphinCore.enableGenerativeRating &&
            transactionId != null &&
            (chat?.state == Chat.State.STREAMING_FIRST || chat?.state == Chat.State.STREAMING)
        ) {
            scheduleGenerativeStreamIdleFallback(transactionId)
        }
    }

    /**
     * Fallback buat backend yang gak pernah nutup stream generative pakai state GENERATED
     * atau ngisi sourceDocuments (lihat komentar isStreamDone di atas) — tanpa ini, tombol
     * rating/favorite di app bisa stuck disabled selamanya walau jawabannya udah selesai.
     *
     * Di-debounce per transactionId: tiap chunk STREAMING/STREAMING_FIRST baru masuk, timer
     * sebelumnya dibatalkan & dijadwalkan ulang. Kalau timernya sempat menyala (artinya gak
     * ada chunk baru lagi dalam DolphinCore.generativeStreamIdleTimeoutMs), anggap stream
     * itu selesai dan tetap panggil fetchGenerativeChatId() seperti alur normal.
     */
    private fun scheduleGenerativeStreamIdleFallback(transactionId: String) {
        generativeStreamIdleDisposableByTransaction.remove(transactionId)?.dispose()
        val disposable = Single.timer(dolphinCore.generativeStreamIdleTimeoutMs, TimeUnit.MILLISECONDS, Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe {
                generativeStreamIdleDisposableByTransaction.remove(transactionId)
                Timber.d(
                    "Stream generative transactionId=$transactionId dianggap selesai " +
                            "(idle ${dolphinCore.generativeStreamIdleTimeoutMs}ms tanpa chunk baru), " +
                            "fetch generativeChatId sebagai fallback."
                )
                fetchGenerativeChatId(transactionId)
            }
        generativeStreamIdleDisposableByTransaction[transactionId] = disposable
        compositeDisposable.add(disposable)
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
        // FIX: reactionEmoji() adalah method instance BaseChatParser, StompConnector tidak
        // extend class itu jadi tidak bisa dipanggil langsung - pakai instance chatHistoryParser
        // yang sudah ada (juga extend BaseChatParser) buat akses fungsi sharednya.
        val displayText = chatHistoryParser.reactionEmoji(quickReply.reactionType) ?: quickReply.label
        sendChat(buildChatPayload(quickReply.value, false, displayText))
    }

    /**
     * Ambil `chat_id` generative untuk sebuah transactionId, dibutuhkan sebagai `id` saat
     * kirim rating lewat sendGenerativeRating(). Chain 2 API (socialId -> contactId -> chat_id),
     * sama seperti alur di web bundle.
     *
     * Kalau chat_id yang didapat ternyata masih "diklaim" transactionId lain (server belum
     * commit record stream ini), retry sampai 5x dengan delay 1.5 detik — sama seperti web.
     *
     * Hasilnya di-post lewat GenerativeRatingEvent. Di-panggil otomatis oleh SDK saat state
     * GENERATED tercapai (kalau `enableGenerativeRating = true`), tapi app boleh panggil
     * manual juga (mis. untuk retry setelah FAILED).
     */
    fun fetchGenerativeChatId(transactionId: String, retryCount: Int = 0) {
        if (!dolphinCore.enableGenerativeRating) return
        if (generativeChatIdByTransaction.containsKey(transactionId)) return
        if (generativeFetchPending.contains(transactionId)) return

        generativeFetchPending.add(transactionId)
        val socialId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"

        compositeDisposable.add(
            dolphinLiveChatApi.getGenerativeChatId(
                socialId = socialId,
                sessionToken = sessionToken,
                accessToken = dolphinAccessToken.accessToken.orEmpty(),
            ).observeOn(AndroidSchedulers.mainThread())
                .subscribe({ chatId ->
                    generativeFetchPending.remove(transactionId)

                    if (chatId.isEmpty()) {
                        EventBus.getDefault().post(
                            GenerativeRatingEvent(Status.FAILED, transactionId, null, "chat_id kosong")
                        )
                        return@subscribe
                    }

                    val alreadyClaimedByAnother = generativeChatIdByTransaction.values.contains(chatId)
                    if (alreadyClaimedByAnother && retryCount < 5) {
                        Timber.d("Generative chat_id $chatId masih diklaim transactionId lain, retry #${retryCount + 1}")
                        compositeDisposable.add(
                            Single.timer(1500, TimeUnit.MILLISECONDS, Schedulers.io())
                                .observeOn(AndroidSchedulers.mainThread())
                                .subscribe { _ -> fetchGenerativeChatId(transactionId, retryCount + 1) }
                        )
                        return@subscribe
                    }

                    generativeChatIdByTransaction[transactionId] = chatId
                    Timber.d("Generative chat_id didapat untuk transactionId=$transactionId -> $chatId")
                    EventBus.getDefault().post(GenerativeRatingEvent(Status.SUCCESS, transactionId, chatId))
                }, { error ->
                    generativeFetchPending.remove(transactionId)
                    Timber.e(error, "Failed to fetch generative chat id for transactionId: $transactionId")
                    EventBus.getDefault().post(
                        GenerativeRatingEvent(Status.FAILED, transactionId, null, error.message)
                    )
                })
        )
    }

    /**
     * Kirim rating 👍/👎 untuk sebuah pesan AI generative. `generativeChatId` didapat dari
     * GenerativeRatingEvent (hasil fetchGenerativeChatId()), bukan dari Chat.id/transactionId.
     *
     * Thumbs up biasanya langsung dikirim tanpa feedback; thumbs down sebaiknya disertai
     * feedback (app yang tampilkan form/modal-nya, SDK cuma expose fungsi kirim ini).
     */
    fun sendGenerativeRating(generativeChatId: String, rating: GenerativeRatingType, feedback: String? = null) {
        if (!dolphinCore.enableGenerativeRating) return

        val ratingValue = when (rating) {
            GenerativeRatingType.UP -> "up"
            GenerativeRatingType.DOWN -> "down"
            GenerativeRatingType.NONE -> null
        }

        val disposable = executeWithValidToken { accessToken ->
            dolphinLiveChatApi.sendGenerativeRating(
                generativeChatId = generativeChatId,
                rating = ratingValue,
                ratingFeedback = feedback,
                sessionToken = sessionToken,
                accessToken = dolphinAccessToken.accessToken ?: accessToken
            ).observeOn(AndroidSchedulers.mainThread())
        }

        compositeDisposable.add(
            disposable.subscribe(
                {
                    Timber.d("Generative rating terkirim: $generativeChatId -> $ratingValue")
                    EventBus.getDefault().post(RatingSubmittedEvent(Status.SUCCESS, generativeChatId, rating))
                },
                { error ->
                    Timber.e(error, "Failed to send generative rating for $generativeChatId")
                    EventBus.getDefault().post(
                        RatingSubmittedEvent(Status.FAILED, generativeChatId, rating, error.message)
                    )
                }
            )
        )
    }

    /**
     * Toggle favorite sebuah chat generative — add (true) atau remove (false).
     * Porting dari POST /webchat/generative/rating di web.
     * Hasilnya di-post lewat FavoriteToggleEvent.
     */
    fun toggleFavoriteChat(generativeChatId: String, isFavorite: Boolean) {
        compositeDisposable.add(
            executeWithValidToken { accessToken ->
                dolphinLiveChatApi.toggleFavoriteChat(
                    generativeChatId = generativeChatId,
                    isFavorite = isFavorite,
                    sessionToken = sessionToken,
                    accessToken = dolphinAccessToken.accessToken ?: accessToken,
                ).observeOn(AndroidSchedulers.mainThread())
            }.subscribe({
                Timber.d("toggleFavoriteChat: $generativeChatId -> isFavorite=$isFavorite")
                EventBus.getDefault().post(FavoriteToggleEvent(Status.SUCCESS, generativeChatId, isFavorite))
            }, { error ->
                Timber.e(error, "toggleFavoriteChat gagal untuk $generativeChatId")
                EventBus.getDefault().post(FavoriteToggleEvent(Status.FAILED, generativeChatId, isFavorite, error.message))
            })
        )
    }

    /**
     * Ambil daftar riwayat ticket/sesi (drawer "Riwayat"). Porting dari POST /webchat/panel/history
     * di web — endpoint ini gak punya param page, jadi "load more" cukup panggil ulang dengan
     * `count` yang lebih besar (mis. 5, lalu 10, 15, dst). Hasilnya di-post lewat HistoryListEvent.
     */
    fun getHistoryList(count: Int = 5) {
        val socialId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
        compositeDisposable.add(
            dolphinLiveChatApi.getPanelHistory(
                sessionToken = sessionToken,
                accessToken = dolphinAccessToken.accessToken.orEmpty(),
                accountId = socialId,
                count = count,
            ).observeOn(AndroidSchedulers.mainThread())
                .subscribe({ response ->
                    val items = response.items.map {
                        HistoryItem(
                            ticketNumber = it.ticketNumber,
                            firstMessageDate = it.firstMessageDate,
                            ticketStatus = it.ticketStatus,
                            topicMessage = it.topicMessage,
                            agentAssigned = it.agentAssigned,
                        )
                    }
                    EventBus.getDefault().post(HistoryListEvent(Status.SUCCESS, items, response.hasMore))
                }, { error ->
                    Timber.e(error, "getHistoryList gagal")
                    EventBus.getDefault().post(HistoryListEvent(Status.FAILED, message = error.message))
                })
        )
    }

    /**
     * Ambil pesan-pesan dalam satu ticket (buka item drawer "Riwayat"). Porting dari
     * POST /webchat/tickethistory — hasilnya di-post lewat ChatHistoryEvent yang sama
     * dengan history percakapan aktif ([getConversation]).
     */
    fun getTicketHistory(ticketNumber: String) {
        val socialId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
        compositeDisposable.add(
            dolphinLiveChatApi.getTicketHistory(
                ticketNumber = ticketNumber,
                accountId = socialId,
                sessionToken = sessionToken,
                accessToken = dolphinAccessToken.accessToken.orEmpty(),
                chatHistoryParser = chatHistoryParser,
            ).observeOn(AndroidSchedulers.mainThread())
                .subscribe({ chatList ->
                    EventBus.getDefault().post(ChatHistoryEvent(Status.SUCCESS, chatList = chatList))
                }, { error ->
                    Timber.e(error, "getTicketHistory gagal untuk $ticketNumber")
                    EventBus.getDefault().post(ChatHistoryEvent(Status.FAILED, message = error.message))
                })
        )
    }

    /** Hapus satu entri ticket dari panel history. Hasilnya di-post lewat HistoryDeleteEvent. */
    fun deleteHistoryItem(ticketNumber: String) {
        val socialId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
        compositeDisposable.add(
            dolphinLiveChatApi.deletePanelHistory(
                ticketNumber = ticketNumber,
                accountId = socialId,
                sessionToken = sessionToken,
                accessToken = dolphinAccessToken.accessToken.orEmpty(),
            ).observeOn(AndroidSchedulers.mainThread())
                .subscribe({
                    Timber.d("deleteHistoryItem: $ticketNumber terhapus")
                    EventBus.getDefault().post(HistoryDeleteEvent(Status.SUCCESS, ticketNumber))
                }, { error ->
                    Timber.e(error, "deleteHistoryItem gagal untuk $ticketNumber")
                    EventBus.getDefault().post(HistoryDeleteEvent(Status.FAILED, ticketNumber, error.message))
                })
        )
    }

    /**
     * Mulai chat baru (tombol "+" widget web) — tutup ticket lama di server SEBELUM app
     * clear tampilan chat lokal, biar server gak nganggep pesan berikutnya masih nyambung
     * ke ticket sebelumnya. Hasilnya di-post lewat NewChatEvent.
     */
    fun startNewChat() {
        val socialId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
        val accessToken = dolphinAccessToken.accessToken.orEmpty()
        compositeDisposable.add(
            dolphinLiveChatApi.closeChat(socialId, sessionToken, accessToken)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({
                    Timber.d("startNewChat: close ticket lama berhasil")
                    EventBus.getDefault().post(NewChatEvent(Status.SUCCESS))
                }, { error ->
                    Timber.e(error, "startNewChat gagal")
                    EventBus.getDefault().post(NewChatEvent(Status.FAILED, error.message))
                })
        )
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

    /**
     * Validasi file terhadap aturan di DolphinCore (karakter nama, ekstensi, ukuran) TANPA
     * mengirimnya. App bisa panggil ini tepat setelah user memilih file, biar error muncul
     * sebelum tombol kirim ditekan. sendFile() juga memvalidasi ulang secara internal,
     * jadi memanggil ini tidak wajib.
     */
    fun validateFile(file: File): FileValidationResult =
        FileValidationHelper.validate(file, dolphinCore)
    fun sendFile(file: File, type: Chat.Type) {
        // Validasi dulu sebelum upload — kalau gagal, jangan hit endpoint sama sekali dan
        // kabari app lewat ChatEvent(MESSAGE_SEND_FAILED) + FileValidationEvent supaya app
        // bisa nampilin alasannya persis (bukan cuma "gagal kirim" tanpa penjelasan).
        val validation = FileValidationHelper.validate(file, dolphinCore)
        if (validation is FileValidationResult.Invalid) {
            Timber.w("File ditolak validasi: ${validation.reason} - ${validation.message}")
            EventBus.getDefault().post(FileValidationEvent(validation.reason, validation.message, file.name))
            EventBus.getDefault().post(
                ChatEvent(null, null, ChatEvent.Status.MESSAGE_SEND_FAILED, ChatEvent.Type.OUTGOING, validation.message)
            )
            return
        }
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
                    fetchGenerativeChatId(transactionId)
                },
                { error -> Timber.e(error, "Failed to cancel streaming for transactionId: $transactionId") },
            )
        )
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