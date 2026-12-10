package com.imi.dolphin.livechat.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatComponentTest {

    @Test fun `MenuItem toQuickReply membawa icon`() {
        val item = ChatComponent.MenuItem(
            title = "Cashback QRIS",
            payload = "menu:cashback_qris",
            icon = "https://example.com/i/bag.png",
        )
        val qr = item.toQuickReply()
        assertEquals("Cashback QRIS", qr.label)
        assertEquals("menu:cashback_qris", qr.value)
        assertEquals("https://example.com/i/bag.png", qr.icon)
    }

    @Test fun `MenuItem tanpa icon menghasilkan QuickReply tanpa icon`() {
        assertNull(ChatComponent.MenuItem(title = "Cek Saldo", payload = "cek saldo").toQuickReply().icon)
    }

    @Test fun `Option toQuickReply tidak punya icon`() {
        val qr = ChatComponent.Option(title = "Visa", payload = "card_1234").toQuickReply()
        assertEquals("Visa", qr.label)
        assertEquals("card_1234", qr.value)
        assertNull(qr.icon)
    }

    @Test fun `QuickReply lama tanpa icon tetap valid`() {
        assertNull(QuickReply(label = "Ya", value = "ya").icon)
    }

    @Test fun `Chat icon default null`() {
        assertNull(Chat(text = "halo").icon)
    }
}
