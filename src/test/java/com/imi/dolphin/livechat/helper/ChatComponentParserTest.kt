package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.ChatComponent
import com.imi.dolphin.livechat.model.ConfirmationAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatComponentParserTest {

    private val radioJson = """{"components":[{"type":"radio","position":"vertical","selected":null,"data":[
        {"title":"Visa","subtitle":"•••• 1234","description":"Rp4.500.000,00 - Tokopedia","payload":"card_1234"},
        {"title":"Master","payload":"card_5678"}]}]}"""

    @Test fun `teks tanpa components dibiarkan`() {
        val r = ChatComponentParser.split("Halo, ini {bukan components}")
        assertEquals("Halo, ini {bukan components}", r.text)
        assertTrue(r.components.isEmpty())
    }

    @Test fun `radio dipisah dari teks`() {
        val r = ChatComponentParser.split("Silahkan pilih:\n\n$radioJson")
        assertEquals("Silahkan pilih:", r.text)
        val radio = r.components.single() as ChatComponent.Radio
        assertEquals(2, radio.options.size)
        assertEquals("card_1234", radio.options[0].payload)
        assertNull(radio.selected)
        assertNull(radio.options[1].subtitle)
    }

    @Test fun `confirmation terima dan tolak`() {
        val json = """Berikut: Rp1.553.550,00
            {"components":[{"type":"confirmation","data":[
            {"title":"Tolak","action":"reject"},
            {"title":"Terima","action":"ACCEPT"},
            {"title":"Rusak","action":"maybe"},
            {"action":"accept"}]}]}"""
        val r = ChatComponentParser.split(json)
        assertEquals("Berikut: Rp1.553.550,00", r.text)
        val c = r.components.single() as ChatComponent.Confirmation
        assertEquals(2, c.data.size) // action tak dikenal & tanpa title dibuang
        assertEquals(ConfirmationAction.REJECT, c.data[0].action)
        assertEquals(ConfirmationAction.ACCEPT, c.data[1].action)
        assertNull(c.selected)
    }

    @Test fun `confirmation selected dari backend`() {
        val r = ChatComponentParser.split(
            """{"components":[{"type":"confirmation","selected":"accept","data":[{"title":"Terima","action":"accept"}]}]}"""
        )
        assertEquals(ConfirmationAction.ACCEPT, (r.components.single() as ChatComponent.Confirmation).selected)
    }

    @Test fun `nilai wire ConfirmationAction bahasa Inggris`() {
        assertEquals("accept", ConfirmationAction.ACCEPT.value)
        assertEquals("reject", ConfirmationAction.REJECT.value)
        assertNull(ConfirmationAction.fromValue("terima"))
    }

    @Test fun `menu payload default ke title`() {
        val r = ChatComponentParser.split(
            """{"components":[{"type":"menu","data":[{"title":"Cashback QRIS","icon":"https://x/y.png"}]}]}"""
        )
        val m = r.components.single() as ChatComponent.Menu
        assertEquals("Cashback QRIS", m.items[0].payload)
        assertEquals("https://x/y.png", m.items[0].icon)
    }

    @Test fun `type tidak dikenal jadi Unknown`() {
        val r = ChatComponentParser.split("""x {"components":[{"type":"slider"}]}""")
        assertEquals("x", r.text)
        assertTrue(r.components.single() is ChatComponent.Unknown)
    }

    @Test fun `streaming belum ketutup menyembunyikan JSON parsial`() {
        val r = ChatComponentParser.split("""Pilih ya {"components":[{"type":"radio","data":[{"ti""")
        assertEquals("Pilih ya", r.text)
        assertTrue(r.components.isEmpty())
    }

    @Test fun `kurung kurawal dalam string tidak merusak balance`() {
        val r = ChatComponentParser.split(
            """{"components":[{"type":"confirmation","data":[{"title":"Ok } {","action":"accept"}]}]} sisa"""
        )
        assertEquals("sisa", r.text)
        assertEquals("Ok } {", (r.components.single() as ChatComponent.Confirmation).data[0].title)
    }
}
