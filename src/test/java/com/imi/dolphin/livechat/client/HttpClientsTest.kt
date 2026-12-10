package com.imi.dolphin.livechat.client

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpClientsTest {

    private val pin = "sha256/" + "A".repeat(43) + "="

    @Test fun `tanpa pin, tidak ada certificate pinner aktif`() {
        val client = HttpClients.builder("https://chat.contoh.id:30000", emptyList()).build()
        assertTrue(client.certificatePinner.pins.isEmpty())
    }

    @Test fun `pin dipasang untuk host dari channelUrl`() {
        val client = HttpClients.builder("https://chat.contoh.id:30000/path", listOf(pin)).build()
        val pins = client.certificatePinner.pins
        assertEquals(1, pins.size)
        assertEquals("chat.contoh.id", pins.first().pattern)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `format pin salah ditolak`() {
        HttpClients.builder("https://chat.contoh.id", listOf("bukan-pin"))
    }
}
