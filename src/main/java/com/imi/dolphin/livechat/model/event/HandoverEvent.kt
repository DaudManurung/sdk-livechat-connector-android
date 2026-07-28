package com.imi.dolphin.livechat.model.event

/**
 * Event yang di-post lewat EventBus saat terjadi TRANSISI status penanganan chat:
 * dari bot ke agent manusia, atau dari agent manusia kembali ke bot.
 *
 * Ini cuma terpost SEKALI per transisi (bukan tiap pesan masuk) — mirip perilaku
 * `exist_separator_message` di web yang cuma nampilin separator "Kamu sekarang terhubung
 * dengan <agent>" sekali pas awal handover, bukan di setiap pesan agent berikutnya.
 *
 * Untuk tahu siapa yang jawab di pesan tertentu (bukan cuma titik transisinya), pakai
 * `chat.dolphinAgent?.isHumanAgent` dari ChatEvent seperti biasa.
 */
data class HandoverEvent(
    // true = baru saja handover ke agent manusia, false = baru saja kembali ditangani bot
    val toHumanAgent: Boolean,
    val agentName: String? = null,
    val agentAvatar: String? = null,
    val transactionId: String? = null,
)