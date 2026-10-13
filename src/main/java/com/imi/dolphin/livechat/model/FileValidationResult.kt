package com.imi.dolphin.livechat.model

sealed class FileValidationResult {

    object Valid : FileValidationResult()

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