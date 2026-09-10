package com.imi.dolphin.livechat.model

/**
 * Hasil validasi file sebelum di-upload. Porting dari `isValidToUpload()` + blok cek
 * `enable_max_upload_file` di web bundle.
 *
 * SDK memvalidasi otomatis di dalam `sendFile()`; app tidak wajib memanggil validasi
 * sendiri, tapi bisa lewat `ChatConnector.validateFile()` kalau mau nampilin error
 * SEBELUM user menekan kirim (mis. langsung setelah file dipilih).
 */
sealed class FileValidationResult {

    object Valid : FileValidationResult()

    /**
     * @param reason alasan teknis kegagalan (buat logging/analitik)
     * @param message pesan yang layak ditampilkan ke user
     */
    data class Invalid(
        val reason: Reason,
        val message: String,
    ) : FileValidationResult()

    enum class Reason {
        /** Nama file (di luar ekstensi) mengandung karakter terlarang: ; . % */
        RESTRICTED_CHARACTER,

        /** Ekstensi file tidak ada di daftar `DolphinCore.acceptFile` */
        EXTENSION_NOT_ACCEPTED,

        /** Ukuran file melebihi `DolphinCore.maxUploadFileMb` */
        EXCEEDS_MAX_SIZE,

        /** File tidak ada / tidak bisa dibaca */
        FILE_NOT_READABLE,
    }
}