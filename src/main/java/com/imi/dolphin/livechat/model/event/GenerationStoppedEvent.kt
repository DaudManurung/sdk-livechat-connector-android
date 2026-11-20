package com.imi.dolphin.livechat.model.event

/**
 * Jawaban AI dihentikan (hasil `cancelStreaming`, atau server melaporkan status `CANCELLED`).
 *
 * @param transactionId `Chat.id` jawaban bot yang dihentikan
 * @param stoppedMessage teks yang sudah sempat tampil; `null` kalau dihentikan sebelum ada teks
 *                       (web menampilkan "Response not generated." + "Stopped generating")
 */
data class GenerationStoppedEvent(
    val transactionId: String,
    val stoppedMessage: String? = null,
)
