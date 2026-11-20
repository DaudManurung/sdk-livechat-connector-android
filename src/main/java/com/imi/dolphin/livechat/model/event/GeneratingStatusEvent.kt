package com.imi.dolphin.livechat.model.event

/**
 * Status generate jawaban AI (hasil polling `/webchat/generating/status`).
 * Dikirim setiap kali nilai [state] berubah, mis. `QUEUEING` lalu `GENERATED`.
 * [transactionId] sama dengan `Chat.id` jawaban bot yang sedang di-generate.
 */
data class GeneratingStatusEvent(
    val transactionId: String,
    val state: String,
) {
    val isGenerated: Boolean get() = state.equals("GENERATED", ignoreCase = true)
}
