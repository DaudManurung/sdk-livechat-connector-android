package com.imi.dolphin.depcheck

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.imi.dolphin.livechat.DolphinLiveChatFactory
import com.imi.dolphin.livechat.contract.ChatConnector
import com.imi.dolphin.livechat.eventbus.EventBus
import com.imi.dolphin.livechat.eventbus.Subscribe
import com.imi.dolphin.livechat.eventbus.ThreadMode
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import com.imi.dolphin.livechat.model.event.ChatEvent
import com.imi.dolphin.livechat.model.event.ConnectEvent
import com.imi.dolphin.livechat.model.event.GenerativeRatingEvent
import com.imi.dolphin.livechat.model.event.Status

/**
 * App uji regresi untuk AAR tunggal. Classpath-nya hanya AAR + kotlin-stdlib.
 * Hasil akhir dicetak sebagai satu baris: "DEPCHECK RESULT: PASS" atau "DEPCHECK RESULT: FAIL <alasan>" (tag DEPCHECK).
 */
class MainActivity : Activity() {
    private lateinit var connector: ChatConnector
    private val handler = Handler(Looper.getMainLooper())
    private var sent = false
    private var gotReply = false
    private var finished = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Classloader app TIDAK boleh melihat library asli: semuanya harus ada (tergeser) di dalam AAR.
        val leaked = HOST_MUST_NOT_SEE.filter { n -> try { Class.forName(n); true } catch (e: Throwable) { false } }
        HOST_MUST_NOT_SEE.forEach { Log.i(TAG, "host melihat $it : ${it in leaked}") }
        if (leaked.isNotEmpty()) return finish("FAIL classloader app melihat $leaked")

        if (BuildConfig.CLIENT_ID.isEmpty() || BuildConfig.CLIENT_SECRET.isEmpty() || BuildConfig.CHANNEL_URL.isEmpty()) {
            return finish("FAIL credential kosong: isi tools/depcheck/local.properties (lihat docs/RELEASE_CHECKLIST.md)")
        }

        // 2. Alur penuh SDK.
        val sdk = DolphinLiveChatFactory.create()
        sdk.init(
            DolphinCore(
                clientId = BuildConfig.CLIENT_ID,
                clientSecret = BuildConfig.CLIENT_SECRET,
                channelUrl = BuildConfig.CHANNEL_URL,
                streamingType = "streaming",
                enableGenerativeRating = true,
            )
        )
        connector = sdk.getConnector(
            DolphinProfile(username = BuildConfig.USERNAME, email = BuildConfig.EMAIL, phoneNumber = BuildConfig.PHONE, uid = null, customerId = null),
            this,
        )
        EventBus.getDefault().register(this)
        connector.connect()
        Log.i(TAG, "connect() dipanggil")
        handler.postDelayed({ finish("FAIL timeout ${TIMEOUT_MS / 1000}s (connect=$sent, balasan=$gotReply)") }, TIMEOUT_MS)
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onConnect(e: ConnectEvent) {
        Log.i(TAG, "ConnectEvent status=${e.status} reason=${e.failureReason}")
        when (e.status) {
            ConnectEvent.Status.SUCCESS -> if (!sent) { sent = true; connector.sendMessage(BuildConfig.TEST_MESSAGE) }
            ConnectEvent.Status.FAILED -> finish("FAIL connect ${e.failureReason}")
            else -> Unit
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onChat(e: ChatEvent) {
        Log.i(TAG, "ChatEvent ${e.status}/${e.type} state=${e.chat?.state} textLen=${e.chat?.text?.length} komponen=${e.chat?.components?.size}")
        if (e.status == ChatEvent.Status.MESSAGE_SEND_FAILED) return finish("FAIL kirim pesan gagal")
        if (sent && e.status == ChatEvent.Status.INCOMING && e.type == ChatEvent.Type.INCOMING) {
            gotReply = true
            if (!BuildConfig.EXPECT_GENERATIVE) handler.postDelayed({ finish("PASS") }, 2000)
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onRating(e: GenerativeRatingEvent) {
        Log.i(TAG, "GenerativeRatingEvent status=${e.status}")
        if (BuildConfig.EXPECT_GENERATIVE) finish(if (e.status == Status.SUCCESS) "PASS" else "FAIL rating ${e.message}")
    }

    private fun finish(result: String) {
        if (finished) return
        finished = true
        Log.i(TAG, "DEPCHECK RESULT: $result")
        handler.removeCallbacksAndMessages(null)
        if (::connector.isInitialized) connector.dispose()
    }

    override fun onDestroy() {
        if (EventBus.getDefault().isRegistered(this)) EventBus.getDefault().unregister(this)
        super.onDestroy()
    }

    private companion object {
        const val TAG = "DEPCHECK"
        const val TIMEOUT_MS = 90_000L
        val HOST_MUST_NOT_SEE = listOf(
            "okhttp3.OkHttpClient", "okio.Buffer", "retrofit2.Retrofit", "io.reactivex.rxjava3.core.Single",
            "com.google.gson.Gson", "org.greenrobot.eventbus.EventBus", "timber.log.Timber",
            "ua.naiksoftware.stomp.StompClient", "androidx.core.app.ActivityCompat",
        )
    }
}
