package com.imi.dolphin.livechat.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DolphinCoreTest {

    private fun core(url: String, allowInsecure: Boolean = false) =
        DolphinCore(clientId = "cid", clientSecret = "RAHASIA-123", channelUrl = url, allowInsecureHttp = allowInsecure)

    @Test fun `https diterima`() {
        assertEquals("https://chat.contoh.id:443", core("https://chat.contoh.id:443").channelUrl)
    }

    @Test fun `http ditolak secara default`() {
        try {
            core("http://chat.contoh.id")
            fail("harus ditolak")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("https://"))
        }
    }

    @Test fun `http diizinkan hanya dengan allowInsecureHttp`() {
        assertEquals("http://10.0.2.2:8080", core("http://10.0.2.2:8080", allowInsecure = true).channelUrl)
    }

    @Test fun `toString tidak membocorkan clientSecret maupun basicToken`() {
        val c = core("https://chat.contoh.id")
        val text = c.toString()
        assertFalse(text.contains("RAHASIA-123"))
        assertFalse(text.contains(c.basicToken))
        assertTrue(text.contains("clientId=cid"))
    }

    @Test fun `default aman - log debug mati dan tanpa pin`() {
        val c = core("https://chat.contoh.id")
        assertFalse(c.enableDebugLog)
        assertTrue(c.certificatePins.isEmpty())
    }

    @Test fun `basicToken sama dengan base64 clientId titik dua clientSecret`() {
        assertEquals(java.util.Base64.getEncoder().encodeToString("cid:RAHASIA-123".toByteArray()), core("https://x.id").basicToken)
    }
}
