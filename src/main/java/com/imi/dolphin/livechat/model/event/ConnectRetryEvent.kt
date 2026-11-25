package com.imi.dolphin.livechat.model.event

/**
 * SDK sedang mencoba menyambung ulang. Dikirim sebelum tiap percobaan, dan selama retry berjalan
 * [ConnectEvent] `FAILED`/`CLOSE` ditahan. Kalau semua percobaan habis, baru `FAILED` lalu `CLOSE` dikirim.
 *
 * @param attempt percobaan ke-berapa (mulai 1)
 * @param maxAttempts batas percobaan (3)
 * @param delayMs jeda sebelum percobaan ini dijalankan
 * @param afterConnected true kalau koneksi sebelumnya sudah pernah berhasil lalu putus (reconnect),
 *                       false kalau ini retry dari connect pertama yang gagal
 * @param reason penyebab kegagalan sebelumnya, teks mentah (bisa null)
 * @param failureReason kategori penyebab kegagalan sebelumnya
 * @param httpCode kode HTTP kalau kegagalan berasal dari respons server
 */
data class ConnectRetryEvent(
    val attempt: Int,
    val maxAttempts: Int,
    val delayMs: Long,
    val afterConnected: Boolean,
    val reason: String? = null,
    val failureReason: ConnectFailureReason? = null,
    val httpCode: Int? = null,
)
