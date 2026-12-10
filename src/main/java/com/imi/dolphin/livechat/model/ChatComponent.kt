package com.imi.dolphin.livechat.model

/** Komponen interaktif yang nempel di teks bot sebagai blok JSON `{"components":[...]}`. */
sealed class ChatComponent {

    /** Pilihan radio. Kalau user pilih, kirim [Option.payload] balik lewat sendReaction(QuickReply(title, payload)). */
    data class Radio(
        val position: String,
        val selected: String?,
        val options: List<Option>,
    ) : ChatComponent()

    /**
     * Konfirmasi Terima / Tolak. Klik **tidak** mengirim payload sebagai pesan chat; app memanggil
     * `ChatConnector.sendConfirmation(action)`. [selected] terisi setelah user memilih (UI mengunci tombol).
     */
    data class Confirmation(
        val selected: ConfirmationAction?,
        val data: List<ConfirmationItem>,
    ) : ChatComponent()

    /** Daftar menu/fitur berbentuk pill (ikon + judul), mis. rekomendasi fitur di sapaan awal. */
    data class Menu(val items: List<MenuItem>) : ChatComponent()

    /** Type belum dikenal SDK. Raw JSON-nya dikasih biar app bisa handle sendiri. */
    data class Unknown(val type: String, val raw: String) : ChatComponent()

    data class Option(
        val title: String,
        val subtitle: String? = null,
        val description: String? = null,
        val payload: String,
    ) {
        /** Siap dipakai buat `ChatConnector.sendReaction(...)`: bubble user = title, yang dikirim = payload. */
        fun toQuickReply() = QuickReply(label = title, value = payload)
    }

    data class ConfirmationItem(
        val title: String,
        val action: ConfirmationAction,
    )

    data class MenuItem(
        val title: String,
        val payload: String,
        /** URL gambar ikon, atau null. */
        val icon: String? = null,
    ) {
        /** Sama seperti [Option.toQuickReply], plus [icon] yang dibawa ke bubble user lewat [Chat.icon]. */
        fun toQuickReply() = QuickReply(label = title, value = payload, icon = icon)
    }
}
