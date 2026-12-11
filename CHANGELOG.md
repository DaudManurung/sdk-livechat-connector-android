# Changelog

Semua perubahan penting SDK Android Dolphin LiveChat dicatat di sini, rilis terbaru di atas.

## Aturan versi

SDK memakai [Semantic Versioning](https://semver.org/lang/id/): `MAJOR.MINOR.PATCH`. Versi ditulis di satu tempat, `sdkVersion` di `version.properties`.

| Naik | Kapan | Dampak ke aplikasi |
|---|---|---|
| **MAJOR** | Aplikasi harus mengubah kode: API publik berubah atau dihapus, package berubah, `minSdk` naik | Baca bagian "Perlu diubah di aplikasi" |
| **MINOR** | Fitur baru yang kompatibel | Ganti file AAR saja |
| **PATCH** | Perbaikan bug dan keamanan, termasuk upgrade library karena CVE, tanpa perubahan API | Ganti file AAR saja |

Setiap rilis: nama file `dolphin-livechat-<versi>.aar`, SHA-256-nya, entri di file ini, dan hasil scan di `docs/CVE_SCAN.md`. Langkah lengkap: `docs/RELEASE_CHECKLIST.md`.

## [Belum dirilis]

- Belum ada.

## [1.0.0] - 2026-12-11

Rilis resmi pertama. SDK dikirim sebagai **satu file AAR** tanpa dependency eksternal.

### Distribusi
- AAR tunggal (`./gradlew singleAar`): OkHttp, Okio, Retrofit, Gson, RxJava, Reactive Streams, Timber, EventBus, dan STOMP dibundel dan dipindahkan ke namespace `com.imi.dolphin.livechat.shaded.*`, sehingga tidak bentrok dengan library di aplikasi. Satu-satunya syarat di aplikasi: Kotlin standard library.
- Aturan R8/ProGuard untuk SDK dan library di dalamnya ikut di AAR.
- `assets/dolphin-livechat/sbom.cdx.json` (CycloneDX) dan `THIRD_PARTY_NOTICES.txt` ikut di AAR.

### Fitur
- Chat teks dan file, jawaban AI streaming, handover ke agent, antrian, riwayat percakapan, rating 👍/👎, favorite, sumber dokumen.
- Komponen interaktif: `radio`, `confirmation`, `menu` (`ChatComponent`).
- `Chat.icon`: ikon pill menu dibawa ke bubble pesan user.
- `DolphinLiveChatVersion.NAME`: versi SDK yang terpasang.
- Opsi `DolphinCore`: `certificatePins`, `enableDebugLog`, `allowInsecureHttp`, `networkLogger`.

### Keamanan
- `channelUrl` wajib `https://`; `http://` hanya dengan `allowInsecureHttp` untuk development.
- Certificate pinning opsional untuk REST dan WebSocket.
- Enkripsi pesan gagal tertutup: pesan tidak dikirim bila enkripsi gagal, pesan masuk yang gagal didekripsi dibuang.
- Tidak ada isi chat, token, kunci enkripsi, maupun data pengguna di Logcat secara default.
- `DolphinCore.toString()` tidak mencetak `clientSecret`.

### Perlu diubah di aplikasi (dibanding build sebelum 1.0.0)
- Import EventBus menjadi `com.imi.dolphin.livechat.eventbus.EventBus`, `Subscribe`, `ThreadMode` (bukan `org.greenrobot.eventbus`).
- Hapus seluruh dependency SDK (Retrofit, OkHttp, RxJava, Gson, EventBus, Timber, Jackson, Java-WebSocket) dari `build.gradle` aplikasi.
- `channelUrl` harus `https://`.
- Log SDK mati secara default; aktifkan `enableDebugLog` / `enableNetworkLogging` hanya di build debug.

### Dihapus
- Dependency Jackson, Java-WebSocket, `core-ktx`, dan `kotlin-reflect` (dulu terbawa lewat Jackson).
