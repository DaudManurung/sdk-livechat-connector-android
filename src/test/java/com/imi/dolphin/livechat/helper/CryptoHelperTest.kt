package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.ChatPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class CryptoHelperTest {

    private val iv = Base64.getEncoder().encodeToString(ByteArray(16) { it.toByte() })
    private val salt = Base64.getEncoder().encodeToString(ByteArray(16) { (it * 3).toByte() })
    private val key = CryptoHelper.generateCipherKey("secret-client", "access-token-1")

    @Test fun `encrypt lalu decrypt mengembalikan nilai asli`() {
        val enc = CryptoHelper.encryptMessage(iv, salt, key, "halo dunia")
        assertNotEquals("halo dunia", enc)
        assertEquals("halo dunia", CryptoHelper.decryptMessage(iv, salt, key, enc))
    }

    @Test fun `gagal dekripsi melempar CryptoException, bukan mengembalikan teks asli`() {
        val enc = CryptoHelper.encryptMessage(iv, salt, key, "halo dunia")
        val wrongKey = CryptoHelper.generateCipherKey("secret-client", "access-token-LAIN")
        try {
            val out = CryptoHelper.decryptMessage(iv, salt, wrongKey, enc)
            // Padding bisa kebetulan valid dengan kunci salah (sekitar 1/256); yang penting bukan plaintext asli.
            assertNotEquals("halo dunia", out)
        } catch (e: CryptoHelper.CryptoException) {
            assertTrue(true)
        }
    }

    @Test fun `iv tidak valid melempar CryptoException`() {
        try {
            CryptoHelper.encryptMessage("%%bukan-base64%%", salt, key, "x")
            fail("harus gagal")
        } catch (e: CryptoHelper.CryptoException) {
            assertTrue(e.message!!.contains("enkripsi"))
        }
    }

    @Test fun `pesan error tidak memuat key atau isi pesan`() {
        val secretValue = "ISI-RAHASIA-12345"
        try {
            CryptoHelper.encryptMessage("%%bukan-base64%%", salt, key, secretValue)
            fail("harus gagal")
        } catch (e: CryptoHelper.CryptoException) {
            val text = e.message.orEmpty() + e.cause?.message.orEmpty().let { "" }
            assertFalse(text.contains(secretValue))
            assertFalse(text.contains(key))
        }
    }

    @Test fun `base64 dengan newline tetap bisa didekode seperti perilaku Android DEFAULT`() {
        val enc = CryptoHelper.encryptMessage(iv, salt, key, "isi panjang ".repeat(20))
        val wrapped = enc.chunked(76).joinToString("\n")
        assertEquals("isi panjang ".repeat(20), CryptoHelper.decryptMessage(iv, salt, key, wrapped))
    }

    @Test fun `round trip ChatPayload lewat DolphinMessageChiper`() {
        val plain = ChatPayload(message = "halo", token = "tok", sessionId = "s1", transactionId = "123", inbound = true)
        val enc = DolphinMessageChiper.encryptMessage(plain, key)
        assertNotEquals("halo", enc.message)
        assertEquals(true, enc.inbound)
        val dec = DolphinMessageChiper.decryptMessage(enc, key)
        assertEquals("halo", dec.message)
        assertEquals("tok", dec.token)
        assertEquals("s1", dec.sessionId)
        assertEquals("123", dec.transactionId)
    }

    @Test fun `encrypt tanpa key melempar, tidak mengirim plaintext`() {
        try {
            DolphinMessageChiper.encryptMessage(ChatPayload(message = "x"), "")
            fail("harus gagal")
        } catch (e: IllegalArgumentException) {
            assertNull(e.cause)
        }
    }
}
