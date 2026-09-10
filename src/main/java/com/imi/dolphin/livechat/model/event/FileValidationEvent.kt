package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.FileValidationResult

/**
 * Di-post saat `sendFile()` menolak sebuah file sebelum upload (nama file mengandung
 * karakter terlarang, ekstensi tidak diizinkan, atau ukurannya melebihi batas).
 *
 * App bisa dengarkan ini untuk menampilkan alasan spesifiknya ke user. `ChatEvent` dengan
 * status MESSAGE_SEND_FAILED juga tetap di-post untuk kompatibilitas dengan app yang
 * belum meng-handle event ini.
 */
data class FileValidationEvent(
    val reason: FileValidationResult.Reason,
    val message: String,
    val fileName: String,
)