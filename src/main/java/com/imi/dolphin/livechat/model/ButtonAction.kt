package com.imi.dolphin.livechat.model

/**
 * Klasifikasi tipe aksi dari satu tombol di dalam ButtonCarousel.
 *
 * Ini mem-porting logic `renderButton()` di web bundle (imi-dolphin-livechat-web-master/js/chat.js)
 * yang menentukan cara handle `buttonAction.value` berdasarkan isinya. Di web, semua percabangan
 * ini (cek "form.client", "payment.client", dst) dilakukan manual tiap kali render tombol. Di SDK
 * ini, klasifikasinya dilakukan sekali saat parsing pesan, jadi aplikasi tinggal switch-case
 * berdasarkan `type` tanpa perlu tahu detail pattern matching-nya.
 */
enum class ButtonActionType {
    /**
     * `value` adalah URL http/https biasa yang tidak cocok kategori khusus di bawah.
     * Setara dengan tombol `<a target="_blank">` di web -> di Android biasanya dibuka lewat
     * Intent.ACTION_VIEW / Custom Tabs / deeplink ke aplikasi lain.
     */
    DEEPLINK,

    /** `value` mengandung "form.client" -> form pengisian data (mini form / webview). */
    FORM,

    /** `value` mengandung "payment.client" -> halaman pembayaran. */
    PAYMENT,

    /** `value` mengandung "think.3dolphins.ai" -> artikel/berita dari Think. */
    THINK,

    /** `value` mengandung "view=widget" -> widget page, di web dirender inline lewat <object>/iframe. */
    WIDGET,

    /** `value` berupa markup HTML mentah (bukan URL) -> render langsung, misal lewat WebView.loadData(). */
    HTML,

    /**
     * `value` bukan URL sama sekali -> bukan link, tapi teks balasan.
     * Setara dengan `outgoingQuickReply()` di web: begitu tombol ditekan, `value` dikirim
     * sebagai pesan biasa ke chat (mirip perilaku QuickReply).
     */
    QUICK_REPLY
}

/**
 * Satu aksi/tombol di dalam sebuah ButtonCarousel item, hasil parsing dari `buttonValues`.
 *
 * @param name label yang ditampilkan di tombol
 * @param value payload mentah tombol (url, html, atau teks balasan, tergantung [type])
 * @param type hasil klasifikasi [value], menentukan cara aplikasi harus menangani tap tombol ini
 */
data class ButtonAction(
    val name: String,
    val value: String,
    val type: ButtonActionType
)