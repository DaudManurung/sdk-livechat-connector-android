package com.imi.dolphin.livechat.implementation

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.imi.dolphin.livechat.client.HttpClients
import com.imi.dolphin.livechat.connector.BaseChatConnector
import com.imi.dolphin.livechat.helper.AuthHelper
import com.imi.dolphin.livechat.helper.PhoneNumberNormalizer
import com.imi.dolphin.livechat.helper.AuthHelper.generateMD5
import com.imi.dolphin.livechat.helper.ChatHistoryParserImpl
import com.imi.dolphin.livechat.helper.ChatParser
import com.imi.dolphin.livechat.helper.ChatParserImpl
import com.imi.dolphin.livechat.helper.CryptoHelper
import com.imi.dolphin.livechat.helper.CryptoHelper.logThis
import com.imi.dolphin.livechat.helper.DolphinLiveChatHelper
import com.imi.dolphin.livechat.helper.DolphinMessageChiper
import com.imi.dolphin.livechat.helper.ConnectFailure
import com.imi.dolphin.livechat.helper.ConnectFailureClassifier
import com.imi.dolphin.livechat.helper.TimberHelper
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.ConfirmationAction
import com.imi.dolphin.livechat.model.ChatPayload
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinAgent
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import com.imi.dolphin.livechat.model.GenerativeRatingType
import com.imi.dolphin.livechat.model.HistoryItem
import com.imi.dolphin.livechat.model.QuickReply
import com.imi.dolphin.livechat.model.event.ChatEvent
import com.imi.dolphin.livechat.model.event.ConnectFailureReason
import com.imi.dolphin.livechat.model.event.ChatHistoryEvent
import com.imi.dolphin.livechat.model.event.ConnectEvent
import com.imi.dolphin.livechat.model.event.ConnectRetryEvent
import com.imi.dolphin.livechat.model.event.GenerativeRatingEvent
import com.imi.dolphin.livechat.model.event.GeneratingStatusEvent
import com.imi.dolphin.livechat.model.event.GenerationStoppedEvent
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
import io.reactivex.rxjava3.core.Completable
import io.reactivex.rxjava3.core.Flowable
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.CompositeDisposable
import io.reactivex.rxjava3.disposables.Disposable
import io.reactivex.rxjava3.schedulers.Schedulers
import okhttp3.ResponseBody
import org.greenrobot.eventbus.EventBus
import org.json.JSONObject
import retrofit2.HttpException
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
    dolphinProfile: DolphinProfile,
    private val context: Context
) :
    BaseChatConnector() {
    // Profile milik pemanggil, hanya untuk menulis balik `uid`. Semua logika SDK memakai salinan dengan nomor ternormalisasi.
    private val callerProfile: DolphinProfile = dolphinProfile
    private val dolphinProfile: DolphinProfile = dolphinProfile.copy(
        phoneNumber = PhoneNumberNormalizer.normalize(dolphinProfile.phoneNumber)
    ).also {
        if (it.phoneNumber != dolphinProfile.phoneNumber) {
            Timber.d("phoneNumber dinormalisasi ke format 62 (nomor lokal 0xxx diganti jadi 62xxx)")
        }
    }

    companion object {
        const val TOPIC_ACK_ENDPOINT: String = "/topic/ack-"
        const val TOPIC_MESSAGE_ENDPOINT: String = "/topic/message-"
        const val WEBCHAT_WEBSOCKET_ENDPOINT: String = "/webchat/websocket?access_token="
        /** Batas SEMUA retry/reconnect di SDK: connect awal, reconnect setelah putus, 401, klaim chat_id, error polling status. */
        const val MAX_RETRIES = 3
        const val RETRY_BASE_DELAY_MS = 1000L
        const val GENERATIVE_POLL_INTERVAL_MS = 1000L
        const val GENERATIVE_ID_MAX_ATTEMPTS = 60
        const val GENERATING_STATUS_MAX_ATTEMPTS = 90
        const val GENERATING_STATUS_MAX_ERRORS = MAX_RETRIES
        // Chunk pertama (STREAMING_FIRST) biasanya cuma placeholder "sedang diproses", jadi timeout idle-nya lebih longgar.
        const val FIRST_CHUNK_IDLE_MULTIPLIER = 5L
        val REGEX_QUICK_REPLY = Regex(".*\\{replies.*")
        val REGEX_BUTTON = Regex(".*\\{button.*")
    }

    private var compositeDisposable: CompositeDisposable = CompositeDisposable()
    private val sharedPreferencesService: SharedPreferencesService = SharedPreferencesService(context)
    private var dolphinAccessToken: DolphinAccessToken = DolphinAccessToken()
        set(value) {
            field = value
            chatHistoryParser.dolphinAccessToken = value
        }
    private val dolphinLiveChatApi: DolphinLiveChatApi = DolphinLiveChatApiImpl(dolphinCore)

    private val chatHistoryParser: ChatHistoryParserImpl =
        ChatHistoryParserImpl(dolphinCore, dolphinAccessToken)

    private lateinit var stompClient: StompClient
    private var sessionId: String = ""
    private var sessionToken: String = AuthHelper.generateBasicToken(dolphinCore)
    private var sessionUid: String = ""
    var expiredDate = LocalDateTime.now()
    private var currentTriggerMenu: String? = dolphinCore.triggerMenu
    private var currentShowTriggerMenu: Boolean = dolphinCore.showTriggerMenu
    private var handedOverToAgent: Boolean = false
    private val generativeFetchPending = mutableSetOf<String>()
    private val generativeChatIdByTransaction = mutableMapOf<String, String>()
    private val generativeStreamIdleDisposableByTransaction = mutableMapOf<String, Disposable>()
    private val generativeTrackingByTransaction = mutableMapOf<String, CompositeDisposable>()
    private val generativeDoneTransactions = mutableSetOf<String>()
    // Teks jawaban AI yang sudah tampil (chunk STREAMING bersifat kumulatif). Dipakai sebagai `stoppedMessage` saat cancel.
    private val streamingTextByTransaction = mutableMapOf<String, String>()

    private var stompDisposables: CompositeDisposable = CompositeDisposable()
    private var retryDisposable: Disposable? = null
    private var connectRetryAttempts = 0
    private var hasConnectedOnce = false

    private fun disconnect() {
        cancelPendingRetry()
        compositeDisposable.dispose()
        stompDisposables.dispose()
        if (::stompClient.isInitialized && stompClient.isConnected) stompClient.disconnect()
        resetCompositeDisposable()
        generativeTrackingByTransaction.clear()
        generativeStreamIdleDisposableByTransaction.clear()
        streamingTextByTransaction.clear()
        handedOverToAgent = false
        hasConnectedOnce = false
        connectRetryAttempts = 0
    }

    private fun cancelPendingRetry() {
        retryDisposable?.dispose()
        retryDisposable = null
    }

    /**
     * Jadwalkan percobaan sambung ulang (connect awal gagal, atau koneksi putus setelah pernah tersambung).
     * Maksimal [MAX_RETRIES] kali dengan jeda 1s, 2s, 4s.
     * @return true kalau retry dijadwalkan (event gagal ditahan), false kalau percobaan sudah habis.
     */
    private fun scheduleConnectRetry(reason: String?, failure: ConnectFailure): Boolean {
        if (connectRetryAttempts >= MAX_RETRIES) return false
        if (retryDisposable?.isDisposed == false) return true

        connectRetryAttempts++
        val delayMs = RETRY_BASE_DELAY_MS shl (connectRetryAttempts - 1)
        Timber.w("STOMP connect gagal ($reason), retry $connectRetryAttempts/$MAX_RETRIES dalam ${delayMs}ms")
        EventBus.getDefault().post(
            ConnectRetryEvent(
                connectRetryAttempts, MAX_RETRIES, delayMs, hasConnectedOnce, reason, failure.reason, failure.httpCode
            )
        )

        retryDisposable = Completable.timer(delayMs, TimeUnit.MILLISECONDS)
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe {
                retryDisposable = null
                connect()
            }
        return true
    }

    private fun postFailed(message: String?, failure: ConnectFailure) {
        EventBus.getDefault().post(
            ConnectEvent(withRetryInfo(message), ConnectEvent.Status.FAILED, failure.reason, failure.httpCode)
        )
    }

    private fun withRetryInfo(message: String?): String? =
        if (connectRetryAttempts > 0) "$message (gagal setelah $connectRetryAttempts kali percobaan ulang)" else message

    private fun resetCompositeDisposable() {
        compositeDisposable.takeIf { !it.isDisposed }?.dispose()
        compositeDisposable = CompositeDisposable()
    }

    /** Dipanggil app (ChatConnector.connect). Memulai koneksi baru dengan hitungan retry yang bersih. */
    fun connectFresh() {
        cancelPendingRetry()
        connectRetryAttempts = 0
        hasConnectedOnce = false
        connect()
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
        if (dolphinCore.multiSession != true) {
            sessionUid = getOrGenerateLocalUid()
            dolphinProfile.uid = sessionUid
            connect()
            return
        }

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
                    callerProfile.uid = sessionUid
                    connect()
                }, { error ->
                    sessionUid = generatedUid
                    dolphinProfile.uid = sessionUid
                    callerProfile.uid = sessionUid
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
        Timber.d("Connecting to: $wsUrl")
        sessionToken = AuthHelper.generatePlainToken(dolphinProfile)

        stompDisposables.dispose()
        stompDisposables = CompositeDisposable()
        if (::stompClient.isInitialized) stompClient.disconnect()

        stompClient = Stomp.over(
            Stomp.ConnectionProvider.OKHTTP, uri, null,
            HttpClients.builder(dolphinCore.channelUrl, dolphinCore.certificatePins).build()
        )
            .withClientHeartbeat(25000)
            .withServerHeartbeat(25000)

        stompDisposables.add(subscribeToLifeCycleStomp())
        stompDisposables.add(subscribeToMessageStomp())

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
                    val failure = ConnectFailureClassifier.classify(error)
                    if (scheduleConnectRetry(error.message, failure)) return@subscribe
                    postFailed(error.message, failure)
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
                    val failure = ConnectFailureClassifier.classify(error)
                    if (scheduleConnectRetry(error.message, failure)) return@subscribe
                    postFailed(error.message, failure)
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
                hasConnectedOnce = true
                connectRetryAttempts = 0
                Timber.tag("Connector").i("STOMP connected with uid: ${dolphinProfile.uid}")
                getQueue()
                restoreActiveChat()
                EventBus.getDefault().post(ConnectEvent(status = ConnectEvent.Status.SUCCESS))
            }
            LifecycleEvent.Type.ERROR -> {
                val detail = lifecycleEvent.message ?: lifecycleEvent.exception?.message
                val message = "STOMP connection error : $detail"
                Timber.logThis().e(message)
                val failure = ConnectFailureClassifier.classify(lifecycleEvent.exception, ConnectFailureReason.SERVER_UNREACHABLE)
                if (scheduleConnectRetry(detail, failure)) return
                postFailed(message, failure)
            }
            LifecycleEvent.Type.CLOSED -> {
                if (retryDisposable != null) return
                // dispose() oleh app membuang subscription lifecycle lebih dulu, jadi CLOSED di sini = koneksi putus (bukan atas kemauan app).
                if (scheduleConnectRetry("koneksi ditutup", ConnectFailure(ConnectFailureReason.SERVER_UNREACHABLE))) return
                Timber.logThis().i("STOMP connection closed.")
                EventBus.getDefault().post(ConnectEvent(status = ConnectEvent.Status.CLOSE))
            }
            LifecycleEvent.Type.FAILED_SERVER_HEARTBEAT -> {
                val message = "STOMP failed server heartbeat..."
                Timber.logThis().i(message)
                val failure = ConnectFailure(ConnectFailureReason.SERVER_UNREACHABLE)
                if (scheduleConnectRetry(message, failure)) return
                postFailed(message, failure)
            }
            else -> return
        }
    }

    private fun <T : Any> Single<T>.retryOnUnauthorized(maxRetries: Int = MAX_RETRIES, delayMs: Long = 800): Single<T> {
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

    /** Muat ulang chat dari tiket yang belum di-close (hanya kalau enableChatHistory = true). */
    private fun restoreActiveChat() {
        if (!dolphinCore.enableChatHistory) return

        val socialId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
        compositeDisposable.add(
            dolphinLiveChatApi.getActiveTicketChat(
                token = sessionToken,
                accountId = socialId,
                accessToken = dolphinAccessToken.accessToken.orEmpty(),
                chatHistoryParser = chatHistoryParser,
            ).retryOnUnauthorized()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ chats ->
                    EventBus.getDefault().post(ChatHistoryEvent(Status.SUCCESS, chatList = chats, message = null))
                    Timber.i("restoreActiveChat: ${chats.size} pesan dari tiket aktif (${chats.mapNotNull { it?.id }.toSet().size} id unik)")
                }, { error ->
                    TimberHelper.logThis().e(error, error.localizedMessage)
                    EventBus.getDefault().post(ChatHistoryEvent(Status.FAILED, message = error.message))
                }),
        )
    }

    /**
     * Error dari subscription topic. Kalau soketnya memang sedang tidak tersambung, penyebabnya sudah dilaporkan
     * lewat lifecycle (ERROR/CLOSED) bersama jalur retry, jadi tidak perlu `FAILED` kedua (dan tidak boleh bocor di sela retry).
     */
    private fun reportTopicError(error: Throwable) {
        Timber.e(error, error.message)
        if (::stompClient.isInitialized && !stompClient.isConnected) return
        val failure = ConnectFailureClassifier.classify(error)
        EventBus.getDefault().post(ConnectEvent(error.message, ConnectEvent.Status.FAILED, failure.reason, failure.httpCode))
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
                { error -> reportTopicError(error) })
    }

    private fun onReceiveMessageStomp(stompMessage: StompMessage) {
        requireNotNull(dolphinAccessToken.accessToken)

        val chatPayloadEncrypted = Gson().fromJson(stompMessage.payload, ChatPayload::class.java)

        val key: String = when (dolphinCore.multiSession) {
            true -> dolphinCore.basicToken
            else -> dolphinAccessToken.accessToken.orEmpty()
        }

        val chatPayload: ChatPayload = try {
            DolphinMessageChiper.decryptMessage(
                chatPayloadEncrypted, CryptoHelper.generateCipherKey(dolphinCore.clientSecret, key)
            )
        } catch (e: CryptoHelper.CryptoException) {
            // Pesan yang tidak bisa didekripsi dibuang; jangan tampilkan teks acak atau putus koneksi.
            Timber.w("Pesan masuk dibuang: dekripsi gagal")
            return
        }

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
                { error -> reportTopicError(error) },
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

        chat?.state = when (chatPayload.messageType) {
            ChatPayload.MESSAGE_TYPE_STREAMING_FIRST -> Chat.State.STREAMING_FIRST
            ChatPayload.MESSAGE_TYPE_STREAMING -> Chat.State.STREAMING
            ChatPayload.MESSAGE_TYPE_GENERATED -> Chat.State.GENERATED
            else -> chat?.state
        }

        if (chat?.state == Chat.State.STREAMING && chat.type == Chat.Type.TEXT) {
            chatPayload.transactionId?.let { streamingTextByTransaction[it] = chat.text.orEmpty() }
        }

        EventBus.getDefault().post(ChatEvent(chat = chat, type = ChatEvent.Type.INCOMING, status = ChatEvent.Status.INCOMING))
        Timber.i("Incoming chat: id=${chat?.id}, type=${chat?.type}, state=${chat?.state}, messageType=${chatPayload.messageType}")

        chat?.dolphinAgent?.let { agent -> checkAndEmitHandover(agent, chatPayload.transactionId) }

        val isStreamDone = chat?.state == Chat.State.GENERATED ||
                (chat?.sourceDocuments != null && chat.sourceDocuments!!.isNotEmpty())
        val transactionId = chatPayload.transactionId
        if (isStreamDone) {
            transactionId?.let { onGenerativeStreamDone(it) }
        } else if (
            dolphinCore.enableGenerativeRating &&
            transactionId != null &&
            !generativeDoneTransactions.contains(transactionId) &&
            (chat?.state == Chat.State.STREAMING_FIRST || chat?.state == Chat.State.STREAMING)
        ) {
            startGenerativeTracking(transactionId)
            val idleMs = if (chat?.state == Chat.State.STREAMING_FIRST) {
                dolphinCore.generativeStreamIdleTimeoutMs * FIRST_CHUNK_IDLE_MULTIPLIER
            } else {
                dolphinCore.generativeStreamIdleTimeoutMs
            }
            scheduleGenerativeStreamIdleFallback(transactionId, idleMs)
        }
    }

    private fun scheduleGenerativeStreamIdleFallback(transactionId: String, idleMs: Long) {
        generativeStreamIdleDisposableByTransaction.remove(transactionId)?.dispose()
        val disposable = Single.timer(idleMs, TimeUnit.MILLISECONDS, Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { _ ->
                generativeStreamIdleDisposableByTransaction.remove(transactionId)
                Timber.d(
                    "Stream generative transactionId=$transactionId dianggap selesai " +
                            "(idle ${idleMs}ms tanpa chunk baru)."
                )
                onGenerativeStreamDone(transactionId)
            }
        generativeStreamIdleDisposableByTransaction[transactionId] = disposable
        compositeDisposable.add(disposable)
    }

    /**
     * `/webchat/generative/id` hanya mengisi `chat_id` SELAMA LLM masih generate (jendela beberapa detik),
     * dan kosong lagi begitu jawaban selesai. Jadi id di-poll dari awal stream dan di-cache per transactionId;
     * event rating baru dikirim setelah jawaban selesai ([onGenerativeStreamDone]).
     */
    private fun startGenerativeTracking(transactionId: String) {
        if (generativeTrackingByTransaction.containsKey(transactionId)) return

        val tracking = CompositeDisposable()
        generativeTrackingByTransaction[transactionId] = tracking
        compositeDisposable.add(tracking)

        pollGenerativeId(transactionId, tracking, 0)
        startGeneratingStatusPolling(transactionId, tracking)
    }

    private fun stopGenerativeTracking(transactionId: String) {
        generativeStreamIdleDisposableByTransaction.remove(transactionId)?.dispose()
        generativeTrackingByTransaction.remove(transactionId)?.let {
            compositeDisposable.remove(it)
            it.dispose()
        }
    }

    private fun pollGenerativeId(transactionId: String, tracking: CompositeDisposable, attempt: Int) {
        if (tracking.isDisposed || generativeChatIdByTransaction.containsKey(transactionId)) return
        if (attempt >= GENERATIVE_ID_MAX_ATTEMPTS) {
            Timber.w("pollGenerativeId: menyerah untuk transactionId=$transactionId setelah $attempt percobaan")
            return
        }

        val socialId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
        val scheduleNext = {
            tracking.add(
                Single.timer(GENERATIVE_POLL_INTERVAL_MS, TimeUnit.MILLISECONDS, Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe { _ -> pollGenerativeId(transactionId, tracking, attempt + 1) }
            )
        }

        tracking.add(
            dolphinLiveChatApi.getGenerativeChatId(
                socialId = socialId,
                sessionToken = sessionToken,
                accessToken = dolphinAccessToken.accessToken.orEmpty(),
            ).observeOn(AndroidSchedulers.mainThread())
                .subscribe({ chatId ->
                    val claimedByAnother = generativeChatIdByTransaction.values.contains(chatId)
                    if (chatId.isNotEmpty() && !claimedByAnother) {
                        generativeChatIdByTransaction[transactionId] = chatId
                        Timber.d("Generative chat_id ditangkap saat generate: transactionId=$transactionId -> $chatId (percobaan ke-${attempt + 1})")
                    } else {
                        scheduleNext()
                    }
                }, { error ->
                    Timber.w(error, "pollGenerativeId gagal (percobaan ke-${attempt + 1}), coba lagi")
                    scheduleNext()
                })
        )
    }

    private fun startGeneratingStatusPolling(transactionId: String, tracking: CompositeDisposable) {
        // `ticketId` di endpoint generating/status = transactionId jawaban bot (BUKAN nomor tiket dari /ticketNumber).
        pollGeneratingStatus(transactionId, tracking, 0, 0, null)
    }

    private fun pollGeneratingStatus(
        transactionId: String,
        tracking: CompositeDisposable,
        attempt: Int,
        errors: Int,
        lastState: String?,
    ) {
        if (tracking.isDisposed) return
        if (attempt >= GENERATING_STATUS_MAX_ATTEMPTS) {
            Timber.w("pollGeneratingStatus: batas percobaan tercapai untuk transactionId=$transactionId")
            return
        }

        val scheduleNext = { nextErrors: Int, state: String? ->
            tracking.add(
                Single.timer(GENERATIVE_POLL_INTERVAL_MS, TimeUnit.MILLISECONDS, Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe { _ ->
                        pollGeneratingStatus(transactionId, tracking, attempt + 1, nextErrors, state)
                    }
            )
        }

        tracking.add(
            dolphinLiveChatApi.getGeneratingStatus(transactionId, sessionToken, dolphinAccessToken.accessToken.orEmpty())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ response ->
                    val state = response.status
                    if (!state.equals(lastState, ignoreCase = true)) {
                        EventBus.getDefault().post(GeneratingStatusEvent(transactionId, state))
                    }

                    if (state.equals("GENERATED", ignoreCase = true)) {
                        onGenerativeStreamDone(transactionId)
                    } else if (state.equals("CANCELLED", ignoreCase = true)) {
                        onGenerativeStreamCancelled(transactionId, streamingTextByTransaction[transactionId])
                    } else {
                        scheduleNext(0, state)
                    }
                }, { error ->
                    // 404 "Generating cache not found" = server belum/tidak punya status untuk transaksi ini, bukan error fatal.
                    val notReadyYet = error is HttpException && error.code() == 404
                    when {
                        notReadyYet -> scheduleNext(errors, lastState)
                        errors + 1 >= GENERATING_STATUS_MAX_ERRORS ->
                            Timber.w(error, "pollGeneratingStatus gagal $GENERATING_STATUS_MAX_ERRORS kali berturut-turut, pakai idle fallback saja")
                        else -> scheduleNext(errors + 1, lastState)
                    }
                })
        )
    }

    /** Jawaban AI selesai: hentikan polling, lalu kirim event rating (id dari cache, atau fetch terakhir kalau belum ada). */
    private fun onGenerativeStreamDone(transactionId: String) {
        if (!dolphinCore.enableGenerativeRating) return
        if (!generativeDoneTransactions.add(transactionId)) return

        stopGenerativeTracking(transactionId)
        streamingTextByTransaction.remove(transactionId)

        val cachedId = generativeChatIdByTransaction[transactionId]
        if (cachedId != null) {
            Timber.d("Jawaban selesai, rating siap: transactionId=$transactionId -> $cachedId")
            EventBus.getDefault().post(GenerativeRatingEvent(Status.SUCCESS, transactionId, cachedId))
        } else {
            fetchGenerativeChatId(transactionId)
        }
    }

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


        chatHistoryParser.dolphinCore = chatHistoryParser.dolphinCore.copy(
            triggerMenu = menu,
            showTriggerMenu = showTriggerMenu
        )

        Timber.d("Trigger menu di-set: menu=\"$menu\", showTriggerMenu=$showTriggerMenu")
    }

    fun sendMessage(message: String) {
        sendChat(buildChatPayload(message, false))
    }

    fun sendReaction(quickReply: QuickReply) {
        val displayText = chatHistoryParser.reactionEmoji(quickReply.reactionType) ?: quickReply.label
        sendChat(buildChatPayload(quickReply.value, false, displayText, quickReply.icon))
    }

    /**
     * Konfirmasi Terima/Tolak. Target: hit endpoint konfirmasi dengan body [ConfirmationAction.value].
     * Endpoint belum tersedia, jadi sengaja kosong (tanpa error ke app/user). Isi di sini begitu API-nya ada.
     */
    fun sendConfirmation(action: ConfirmationAction) {
        // TODO(api): panggil endpoint konfirmasi dengan body { action.value }.
    }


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
                    if (alreadyClaimedByAnother && retryCount < MAX_RETRIES) {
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

    fun startNewChat() {
        val socialId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
        val accessToken = dolphinAccessToken.accessToken.orEmpty()

        compositeDisposable.add(
            dolphinLiveChatApi.clearContact(socialId, sessionToken, accessToken)
                .doOnSuccess { response ->
                    val body = response.string()
                    if (body.contains("\"status\":\"error\"")) {
                        Timber.e("startNewChat: clear contact gagal (server, non-fatal): $body")
                    } else {
                        Timber.d("startNewChat: clear contact berhasil")
                    }
                }
                .ignoreElement()
                .onErrorComplete { error ->
                    Timber.e(error, "startNewChat: clear contact gagal (non-fatal)")
                    true
                }
                .andThen(dolphinLiveChatApi.closeChat(socialId, sessionToken, accessToken))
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

    private fun buildChatPayload(
        message: String,
        triggerMenu: Boolean = false,
        displayText: String? = null,
        icon: String? = null,
    ): ChatPayload {
        val result = ChatPayload(
            message = message,
            messageHash = message.generateMD5(),
            sessionId = sessionId,
            token = sessionToken,
        )

        if (!triggerMenu) {
            EventBus.getDefault().post(
                ChatEvent("", generateOutgoingChatText(result, displayText, icon), ChatEvent.Status.INCOMING, ChatEvent.Type.OUTGOING)
            )
        }

        return result
    }

    private fun generateOutgoingChatText(message: ChatPayload, displayText: String? = null, icon: String? = null): Chat? {
        val transactionId = message.transactionId?.takeIf { it.isNotEmpty() } ?: return null
        val timestamp = Calendar.getInstance().apply { timeInMillis = transactionId.toLong() }.time

        return Chat(
            id = transactionId,
            answer = false,
            text = displayText ?: message.message,
            type = Chat.Type.TEXT,
            createdAt = timestamp,
            state = Chat.State.SENDING,
            icon = icon,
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

    fun validateFile(file: File): FileValidationResult =
        FileValidationHelper.validate(file, dolphinCore)

    fun sendFile(file: File, type: Chat.Type) {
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

    /**
     * Hentikan jawaban AI yang sedang generate. Request-nya sama dengan web: butuh nomor tiket aktif (/ticketNumber),
     * dan `stoppedMessage` = teks yang sudah tampil, atau `stoppedBeforeGenerate=true` kalau belum ada teks.
     */
    fun cancelStreaming(transactionId: String) {
        val socialId = "${dolphinProfile.phoneNumber}-${dolphinProfile.username}"
        val partialText = streamingTextByTransaction[transactionId]

        val disposable = executeWithValidToken { accessToken ->
            val token = dolphinAccessToken.accessToken ?: accessToken
            dolphinLiveChatApi.getTicketNumber(sessionToken, token)
                .flatMap { ticketNumber ->
                    dolphinLiveChatApi.cancelGenerating(
                        transactionId = transactionId,
                        contactId = socialId,
                        ticketNumber = ticketNumber,
                        sessionToken = sessionToken,
                        accessToken = token,
                        stoppedMessage = partialText,
                    )
                }
                .observeOn(AndroidSchedulers.mainThread())
        }

        compositeDisposable.add(
            disposable.subscribe(
                { response ->
                    Timber.d("Streaming cancelled for transactionId: $transactionId, response=${response.string()}")
                    onGenerativeStreamCancelled(transactionId, partialText)
                },
                { error -> Timber.e(error, "Failed to cancel streaming for transactionId: $transactionId") },
            )
        )
    }

    /** Jawaban dihentikan user: hentikan polling dan JANGAN kirim event rating (jawaban yang dihentikan tidak bisa di-rating). */
    private fun onGenerativeStreamCancelled(transactionId: String, stoppedMessage: String?) {
        if (!generativeDoneTransactions.add(transactionId)) return
        stopGenerativeTracking(transactionId)
        streamingTextByTransaction.remove(transactionId)
        EventBus.getDefault().post(GenerationStoppedEvent(transactionId, stoppedMessage?.takeIf { it.isNotEmpty() }))
    }

    private fun onSendFile(response: ResponseBody, chatPayload: ChatPayload) {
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
            attFiletype = type.name.lowercase()
        )
    }

    fun dispose() {
        disconnect()
    }

    private fun <T : Any> executeWithValidToken(action: (String) -> Single<T>): Single<T> {
        return if (isTokenExpired()) {
            getAuthToken().flatMap { authToken -> action(authToken) }
        } else {
            // defer: exception dari action (mis. enkripsi gagal) menjadi onError, bukan dilempar ke pemanggil.
            Single.defer { action(dolphinAccessToken.accessToken!!) }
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