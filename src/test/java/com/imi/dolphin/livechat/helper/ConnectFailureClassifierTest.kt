package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.event.ConnectFailureReason
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Response
import retrofit2.adapter.rxjava3.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ConnectFailureClassifierTest {

    private fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody("text/plain".toMediaType())))

    @Test fun `dns gagal jadi NO_INTERNET`() {
        assertEquals(ConnectFailureReason.NO_INTERNET, ConnectFailureClassifier.classify(UnknownHostException("x")).reason)
    }

    @Test fun `koneksi ditolak dan timeout jadi SERVER_UNREACHABLE`() {
        assertEquals(ConnectFailureReason.SERVER_UNREACHABLE, ConnectFailureClassifier.classify(ConnectException("refused")).reason)
        assertEquals(ConnectFailureReason.SERVER_UNREACHABLE, ConnectFailureClassifier.classify(SocketTimeoutException()).reason)
    }

    @Test fun `exception dibungkus Exception(t) tetap terdeteksi lewat cause`() {
        // Pola OkHttpConnectionProvider: LifecycleEvent.ERROR membawa new Exception(t)
        val wrapped = Exception(ConnectException("refused"))
        assertEquals(ConnectFailureReason.SERVER_UNREACHABLE, ConnectFailureClassifier.classify(wrapped).reason)
        assertEquals(ConnectFailureReason.NO_INTERNET, ConnectFailureClassifier.classify(Exception(UnknownHostException())).reason)
    }

    @Test fun `http 5xx 401 dan lainnya`() {
        ConnectFailureClassifier.classify(http(503)).let {
            assertEquals(ConnectFailureReason.SERVER_ERROR, it.reason); assertEquals(503, it.httpCode)
        }
        assertEquals(ConnectFailureReason.UNAUTHORIZED, ConnectFailureClassifier.classify(http(401)).reason)
        assertEquals(ConnectFailureReason.UNAUTHORIZED, ConnectFailureClassifier.classify(http(403)).reason)
        assertEquals(ConnectFailureReason.UNKNOWN, ConnectFailureClassifier.classify(http(404)).reason)
    }

    @Test fun `websocket upgrade ditolak membawa kode HTTP di pesan`() {
        val t = Exception(java.net.ProtocolException("Expected HTTP 101 response but was '503 Service Unavailable'"))
        ConnectFailureClassifier.classify(t).let {
            assertEquals(ConnectFailureReason.SERVER_ERROR, it.reason); assertEquals(503, it.httpCode)
        }
    }

    @Test fun `tidak dikenal pakai fallback`() {
        val f = ConnectFailureClassifier.classify(IOException("aneh"), ConnectFailureReason.SERVER_UNREACHABLE)
        assertEquals(ConnectFailureReason.SERVER_UNREACHABLE, f.reason)
        assertNull(f.httpCode)
        assertEquals(ConnectFailureReason.UNKNOWN, ConnectFailureClassifier.classify(null).reason)
    }
}
