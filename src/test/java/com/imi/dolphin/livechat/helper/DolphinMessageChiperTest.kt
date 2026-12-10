package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.ChatPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Menguji pemilihan field @Encrypt (Java reflection). AES-nya sendiri tidak diuji di JVM karena
 * CryptoHelper memakai android.util.Base64 (stub di unit test).
 */
class DolphinMessageChiperTest {

    private val expected = setOf(
        "agent", "agentAvatar", "agentName", "label", "message", "token", "sessionId",
        "attFilename", "attFiletype", "attFilepath", "attUrl", "event", "transactionId", "sourceDocument",
    )

    @Test fun `field Encrypt persis 14 field yang diharapkan`() {
        assertEquals(expected, DolphinMessageChiper.encryptedFields.map { it.name }.toSet())
    }

    @Test fun `hanya field Encrypt yang ditransform, sisanya tetap`() {
        val msg = ChatPayload(
            message = "halo", token = "tok", sessionId = "s1", transactionId = "123", attUrl = "u",
            inbound = true, outbound = false, messageHash = "hash", language = "id", iv = "iv", salt = "salt",
        )
        DolphinMessageChiper.processMessageProperties(msg) { "X$it" }

        assertEquals("Xhalo", msg.message)
        assertEquals("Xtok", msg.token)
        assertEquals("Xs1", msg.sessionId)
        assertEquals("X123", msg.transactionId)
        assertEquals("Xu", msg.attUrl)

        assertEquals(true, msg.inbound)
        assertEquals(false, msg.outbound)
        assertEquals("hash", msg.messageHash)
        assertEquals("id", msg.language)
        assertEquals("iv", msg.iv)
        assertEquals("salt", msg.salt)
    }

    @Test fun `field null dan kosong dilewati`() {
        val msg = ChatPayload(message = "x", agent = null, label = "")
        DolphinMessageChiper.processMessageProperties(msg) { "X$it" }
        assertNull(msg.agent)
        assertEquals("", msg.label)
        assertEquals("Xx", msg.message)
    }
}
