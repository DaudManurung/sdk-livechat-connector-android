package com.imi.dolphin.livechat

/**
 * Versi SDK yang sedang dipakai aplikasi, mis. untuk log diagnostik atau laporan dukungan.
 * Nilainya berasal dari `sdkVersion` di version.properties saat AAR dibangun.
 */
object DolphinLiveChatVersion {
    const val NAME: String = BuildConfig.SDK_VERSION
}
