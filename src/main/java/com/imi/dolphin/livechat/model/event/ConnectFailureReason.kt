package com.imi.dolphin.livechat.model.event

/**
 * Kategori penyebab koneksi gagal, biar app bisa nampilin pesan yang pas tanpa parse teks error mentah.
 * Teks aslinya tetap ada di `message` / `reason` pada event.
 */
enum class ConnectFailureReason {
    /** Device tidak punya jaringan / DNS gagal resolve host. */
    NO_INTERNET,

    /** Host ada tapi tidak bisa dijangkau: koneksi ditolak, timeout, atau soket putus. Biasanya channel/server mati. */
    SERVER_UNREACHABLE,

    /** Server menjawab HTTP 5xx (error / maintenance). */
    SERVER_ERROR,

    /** Server menolak kredensial atau sesi (HTTP 401/403). */
    UNAUTHORIZED,

    UNKNOWN,
}
