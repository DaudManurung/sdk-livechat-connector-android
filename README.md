# Dolphin LiveChat SDK (Android)

SDK Kotlin untuk menghubungkan aplikasi Android ke live chat [3Dolphins](https://3dolphins.ai).

- Min Android API **26**, Java **11+**
- Dikirim sebagai **satu file AAR**, tanpa dependency tambahan di sisi app (kecuali Kotlin stdlib)
- Event dikirim lewat **EventBus** bawaan SDK (`com.imi.dolphin.livechat.eventbus`)
- Mendukung: chat teks & file, bot streaming, handover ke agent, antrian, riwayat chat, rating 👍/👎, favorite, dan sumber dokumen
- Referensi teknis per fungsi, event, dan endpoint: [docs/TECHNICAL.md](docs/TECHNICAL.md)

---

## Daftar isi

1. [Instalasi](#1-instalasi)
2. [Quick start](#2-quick-start)
3. [Konfigurasi `DolphinCore`](#3-konfigurasi-dolphincore)
4. [Profil user `DolphinProfile`](#4-profil-user-dolphinprofile)
5. [Method `ChatConnector`](#5-method-chatconnector)
6. [Event](#6-event)
7. [Model `Chat`](#7-model-chat)
8. [Fitur](#8-fitur)
9. [Lifecycle](#9-lifecycle)
10. [ProGuard / R8](#10-proguard--r8)
11. [Build SDK](#11-build-sdk)

---

## 1. Instalasi

### a. Taruh AAR

SDK dikirim sebagai **satu file**: `dolphin-livechat-single-<yyMMdd-HHmm>.aar` (cara build-nya di [bab 11](#11-build-sdk)). Copy ke `app/libs/`, lalu di `app/build.gradle.kts`:

```kotlin
dependencies {
    implementation(fileTree("libs") { include("*.aar") })
}
```

Itu saja. Library yang dipakai SDK (OkHttp, Okio, Retrofit, Gson, RxJava, EventBus, Timber, STOMP) **sudah ada di dalam AAR** dengan nama package yang digeser, jadi:

- tidak ada yang perlu diunduh dari Maven/CDN (aman untuk jaringan dengan proxy/whitelist ketat);
- tidak bentrok dengan library yang sama di app (mis. app memakai OkHttp versi lain).

Syarat di sisi app:

| Syarat | Keterangan |
|---|---|
| `minSdk` 26, Java 11+ | |
| Kotlin stdlib | Otomatis ada di project Kotlin. App Java murni: tambahkan `org.jetbrains.kotlin:kotlin-stdlib` |
| Permission `INTERNET` | Sudah dibawa SDK lewat manifest |

> Cukup **satu** AAR aktif di `libs/`. Hapus versi lama saat update, kalau tidak akan muncul error *duplicate class*.

### b. Import EventBus dari SDK

Event diterima lewat EventBus **bawaan SDK**, bukan `org.greenrobot.eventbus`:

```kotlin
import com.imi.dolphin.livechat.eventbus.EventBus
import com.imi.dolphin.livechat.eventbus.Subscribe
import com.imi.dolphin.livechat.eventbus.ThreadMode
```

> Kalau tidak sengaja meng-import `org.greenrobot.eventbus.*` (mis. karena app juga memakai EventBus sendiri), handler **tidak akan pernah dipanggil**: itu bus yang berbeda. Keduanya boleh hidup berdampingan, asal import-nya benar.

### c. Lisensi komponen pihak ketiga

AAR memuat daftar komponen dan teks lisensinya:

- `assets/dolphin-livechat/THIRD_PARTY_NOTICES.txt`: komponen, versi, lisensi (Apache-2.0; `reactive-streams` MIT-0; STOMP MIT)
- `assets/dolphin-livechat/sbom.cdx.json`: daftar yang sama dalam format CycloneDX, untuk pemindai SCA/SBOM

Karena package-nya digeser, scanner dependency tidak akan mengenali library itu dari nama class. Pakai `sbom.cdx.json` sebagai acuan.

### d. (Alternatif) AAR biasa + dependency terpisah

Untuk tim yang ingin mengatur versi library sendiri, `./gradlew assembleRelease` menghasilkan AAR **tanpa** library di dalamnya (`dolphin-livechat-release-<yyMMdd-HHmm>.aar`). App lalu wajib menambahkan:

```kotlin
implementation("com.squareup.retrofit2:retrofit:2.11.0")
implementation("com.squareup.retrofit2:converter-gson:2.11.0")
implementation("com.squareup.retrofit2:adapter-rxjava3:2.9.0")
implementation("com.squareup.okhttp3:okhttp:4.12.0")
implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
implementation("io.reactivex.rxjava3:rxjava:3.1.10")
implementation("io.reactivex.rxjava3:rxandroid:3.0.2")
implementation("org.greenrobot:eventbus:3.3.1")
implementation("com.jakewharton.timber:timber:5.0.1")
```

Pada AAR biasa, EventBus-nya adalah `org.greenrobot.eventbus.*`. Kalau ada yang terlewat, app crash `NoClassDefFoundError` saat runtime.

---

## 2. Quick start

```kotlin
import com.imi.dolphin.livechat.DolphinLiveChatFactory
import com.imi.dolphin.livechat.contract.ChatConnector
import com.imi.dolphin.livechat.eventbus.EventBus      // EventBus bawaan SDK
import com.imi.dolphin.livechat.eventbus.Subscribe
import com.imi.dolphin.livechat.eventbus.ThreadMode
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import com.imi.dolphin.livechat.model.event.ChatEvent
import com.imi.dolphin.livechat.model.event.ConnectEvent

class ChatActivity : AppCompatActivity() {

    private lateinit var chatConnector: ChatConnector

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Init SDK
        val dolphinLiveChat = DolphinLiveChatFactory.create()
        dolphinLiveChat.init(
            DolphinCore(
                clientId = "<CLIENT_ID>",
                clientSecret = "<CLIENT_SECRET>",
                channelUrl = "<CHANNEL_URL>",
            )
        )

        // 2. Ambil connector
        val profile = DolphinProfile(
            username = "Budi",
            email = "budi@example.com",
            phoneNumber = "08123456789",
        )
        chatConnector = dolphinLiveChat.getConnector(profile, this)

        // 3. Dengarkan event
        EventBus.getDefault().register(this)

        // 4. Connect
        chatConnector.connect()
    }

    // 5. Terima event
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onConnect(e: ConnectEvent) {
        if (e.status == ConnectEvent.Status.SUCCESS) {
            chatConnector.sendMessage("Halo!")
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onChat(e: ChatEvent) {
        when (e.status) {
            ChatEvent.Status.INCOMING -> { }
            ChatEvent.Status.MESSAGE_SENT -> { }
            ChatEvent.Status.MESSAGE_SEND_FAILED -> { }
            ChatEvent.Status.MESSAGE_READ -> { }
            ChatEvent.Status.AGENT_TYPING -> { }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
        chatConnector.dispose()
    }
}
```

Alurnya: **init → getConnector → register EventBus → connect → kirim/terima pesan → dispose**.

> Jangan hardcode `clientSecret` di source code yang di-commit. Simpan di `local.properties` / `BuildConfig` / secret manager.

---

## 3. Konfigurasi `DolphinCore`

Wajib diisi: `clientId`, `clientSecret`, `channelUrl`. Sisanya opsional.

| Parameter | Default | Fungsi |
|---|---|---|
| `clientId` | – | Client ID dari 3Dolphins |
| `clientSecret` | – | Client secret dari 3Dolphins |
| `channelUrl` | – | URL server channel. **Wajib `https://`**; `http://` ditolak saat `DolphinCore` dibuat |
| `triggerMenu` | `null` | Menu/topik yang otomatis dikirim ke bot saat connect |
| `showTriggerMenu` | `false` | Aktifkan trigger menu |
| `enableChatHistory` | `false` | Saat connect, chat dari tiket yang **belum di-close** otomatis dimuat (lewat `ChatHistoryEvent`). Tiket yang sudah di-close tidak dimuat lagi, jadi setelah `startNewChat()` chat mulai kosong. Kalau gagal dimuat, `ChatHistoryEvent` berstatus `FAILED` (isi `message`). Method riwayat (`getHistoryList`, `getTicketHistory`, ...) tetap bisa dipakai walau flag ini `false` |
| `enableChatQueue` | `false` | Aktifkan antrian agent (muncul `QueueEvent`) |
| `multiSession` | `null` | Atur mode multi session |
| `streamingType` | `null` | Mode jawaban bot, contoh `"streaming"` |
| `generativeStreamIdleTimeoutMs` | `6000` | Cadangan: batas diam antar chunk sebelum jawaban dianggap selesai (ms). Untuk chunk pertama (placeholder "sedang diproses") dipakai 5x nilai ini. Normalnya selesai terdeteksi lewat `generating/status` |
| `enableGenerativeRating` | `false` | Aktifkan rating 👍/👎 untuk jawaban AI |
| `enableShowDocumentSource` | `false` | Sertakan sumber dokumen di jawaban AI |
| `acceptFile` | `null` | Ekstensi file yang boleh diupload |
| `maxUploadFileMb` | `null` | Batas ukuran upload (MB) |
| `maxUploadMessage` | `"Ukuran file melebihi batas maksimum [max_filesize]."` | Pesan error kalau file terlalu besar |
| `enableNetworkLogging` | `false` | Tampilkan log request/response HTTP di Logcat. **Hanya untuk debug**, isinya memuat token dan data chat |
| `networkLogger` | `null` | Callback penerima baris log HTTP (pengganti Logcat) saat `enableNetworkLogging = true` |
| `enableDebugLog` | `false` | Log internal SDK ke Logcat. **Hanya untuk debug**. Saat `false`, SDK tidak menulis isi chat, token, atau data user ke Logcat |
| `certificatePins` | kosong | Certificate pinning untuk host `channelUrl` (REST dan WebSocket), format `sha256/<base64>`. Sertakan minimal 2 pin (aktif + cadangan) |
| `allowInsecureHttp` | `false` | Izinkan `http://`/`ws://`. **Hanya untuk development lokal** |

> Contoh aman untuk build debug vs release: `enableNetworkLogging = BuildConfig.DEBUG`, `enableDebugLog = BuildConfig.DEBUG`. `DolphinCore.toString()` tidak mencetak `clientSecret`.

Contoh:

```kotlin
DolphinCore(
    clientId = "<CLIENT_ID>",
    clientSecret = "<CLIENT_SECRET>",
    channelUrl = "<CHANNEL_URL>",
    enableChatHistory = true,
    streamingType = "streaming",
    enableGenerativeRating = true,
    enableShowDocumentSource = true,
    maxUploadFileMb = 10,
)
```

`init()` cukup dipanggil **sekali**, misalnya saat startup.

---

## 4. Profil user `DolphinProfile`

| Field | Wajib | Keterangan |
|---|---|---|
| `username` | ✅ | Nama user |
| `email` | ✅ | Email user |
| `phoneNumber` | ✅ | Nomor HP user. SDK otomatis mengubah format lokal `0812...` (dan `+62...`) menjadi `62812...`, sama dengan web widget, supaya user yang sama di web dan mobile memakai contact yang sama |
| `customerId` | – | ID customer di sistem kamu |
| `uid` | – | ID unik user |
| `customVariableJsonArray` | – | Data tambahan yang ikut dikirim ke server (`JSONArray`) |

Contoh custom variable:

```kotlin
val vars = JSONArray().apply {
    put(JSONObject().put("name", "Doni"))
}
val profile = DolphinProfile(
    username = "Doni",
    email = "doni@example.com",
    phoneNumber = "0812xxxx",
    customVariableJsonArray = vars,
)
```

---

## 5. Method `ChatConnector`

Didapat dari `dolphinLiveChat.getConnector(profile, context)`.

### Koneksi

| Method | Fungsi |
|---|---|
| `connect()` | Mulai koneksi & sesi chat. Hasil lewat `ConnectEvent` |
| `dispose()` | Putuskan koneksi & bersihkan resource |
| `isHandedOverToAgent()` | `true` kalau chat sedang ditangani agent manusia |
| `setTriggerMenu(menu, showTriggerMenu = true)` | Set menu otomatis. **Panggil sebelum `connect()`** |

### Kirim pesan

| Method | Fungsi |
|---|---|
| `sendMessage(message)` | Kirim teks |
| `sendFile(file, type)` | Kirim file. `type`: `IMAGE`, `DOCUMENT`, `AUDIO`, `VIDEO` |
| `validateFile(file)` | Cek file valid atau tidak **tanpa** mengirim. Opsional, `sendFile` sudah validasi sendiri |
| `sendReaction(quickReply)` | Kirim reaction 👍/👎 dari `QuickReply` |
| `cancelStreaming(transactionId)` | Hentikan jawaban bot yang sedang streaming |
| `sendConfirmation(action)` | Kirim pilihan komponen `confirmation` (`ConfirmationAction.ACCEPT` / `REJECT`). Bukan pesan chat; endpoint belum tersedia, saat ini belum melakukan apa-apa |

### Rating & favorite (jawaban AI)

| Method | Fungsi |
|---|---|
| `sendGenerativeRating(generativeChatId, rating, feedback?)` | Kirim 👍/👎. `rating`: `UP` / `DOWN`. `feedback` opsional |
| `toggleFavoriteChat(generativeChatId, isFavorite)` | Tambah / hapus favorite |
| `fetchGenerativeChatId(transactionId)` | Ambil ID rating. Biasanya otomatis, panggil manual hanya untuk retry |

### Riwayat

| Method | Fungsi |
|---|---|
| `getHistoryList(count = 5)` | Ambil daftar riwayat |
| `getTicketHistory(ticketNumber)` | Ambil isi pesan satu riwayat |
| `deleteHistoryItem(ticketNumber)` | Hapus satu riwayat |
| `startNewChat()` | Mulai chat baru (tutup ticket lama di server) |

> Hasil dari method di atas datang lewat **event**, bukan return value (kecuali `validateFile` dan `isHandedOverToAgent`).

---

## 6. Event

Daftarkan receiver sekali, lalu buat `@Subscribe` untuk event yang dibutuhkan:

```kotlin
EventBus.getDefault().register(this)
EventBus.getDefault().unregister(this)
```

Pakai `@Subscribe(threadMode = ThreadMode.MAIN)` kalau handler-nya menyentuh UI.

| Event | Kapan muncul | Isi penting |
|---|---|---|
| `ConnectEvent` | Hasil `connect()` | `status` (`SUCCESS`/`FAILED`/`CLOSE`), `message`, `failureReason`, `httpCode` |
| `ConnectRetryEvent` | SDK sedang menyambung ulang (connect awal gagal, atau koneksi putus setelah tersambung) | `attempt`, `maxAttempts`, `delayMs`, `afterConnected`, `reason`, `failureReason`, `httpCode` |
| `ChatEvent` | Pesan masuk / keluar / status pesan | `status`, `type`, `chat`, `errorMessage` |
| `HandoverEvent` | Chat pindah bot ↔ agent | `toHumanAgent`, `agentName`, `agentAvatar` |
| `QueueEvent` | Posisi antrian berubah | `queue` |
| `ChatHistoryEvent` | Hasil `getTicketHistory()` / riwayat percakapan aktif | `status`, `chatList` |
| `HistoryListEvent` | Hasil `getHistoryList()` | `items`, `hasMore` |
| `HistoryDeleteEvent` | Hasil `deleteHistoryItem()` | `status`, `ticketNumber` |
| `NewChatEvent` | Hasil `startNewChat()` | `status` |
| `GenerativeRatingEvent` | Jawaban AI **sudah selesai** dan tombol 👍/👎 boleh ditampilkan | `status`, `transactionId`, `generativeChatId` |
| `GeneratingStatusEvent` | Status generate jawaban AI berubah (`QUEUEING` → `GENERATED`) | `transactionId`, `state`, `isGenerated` |
| `GenerationStoppedEvent` | Jawaban AI dihentikan (hasil `cancelStreaming`) | `transactionId`, `stoppedMessage` (null = dihentikan sebelum ada teks) |
| `RatingSubmittedEvent` | Hasil `sendGenerativeRating()` | `generativeChatId`, `rating`, `status` |
| `FavoriteToggleEvent` | Hasil `toggleFavoriteChat()` | `generativeChatId`, `isFavorite` |
| `FileValidationEvent` | `sendFile()` menolak file | `reason`, `message`, `fileName` |

Event hasil request punya `status` (`SUCCESS` / `FAILED` / `CLOSE`). Selalu cek `status` sebelum memakai datanya.

### Status `ChatEvent`

| Status | Arti |
|---|---|
| `INCOMING` | Ada pesan masuk (`chat` terisi) |
| `MESSAGE_SENT` | Pesan kamu terkirim |
| `MESSAGE_SEND_FAILED` | Gagal kirim, lihat `errorMessage` |
| `MESSAGE_READ` | Pesan dibaca |
| `AGENT_TYPING` | Agent sedang mengetik |

---

## 7. Model `Chat`

| Field | Keterangan |
|---|---|
| `id` | ID pesan |
| `answer` | `true` kalau pesan dari bot/agent |
| `text` | Isi teks. Bisa berisi markdown dan link; SDK tidak merendernya, dan URL polos perlu di-*linkify* oleh app. Lihat [TECHNICAL.md bagian 8.9](docs/TECHNICAL.md#89-format-teks-balasan-markdown-dan-link) |
| `type` | `TEXT`, `IMAGE`, `DOCUMENT`, `AUDIO`, `VIDEO`, `QUICK_REPLY`, `BUTTON_CAROUSEL` |
| `state` | Status pesan, lihat tabel di bawah |
| `mediaLink` | URL media (untuk tipe file) |
| `createdAt` | Waktu pesan |
| `dolphinAgent` | Info agent (kalau dari agent) |
| `quickReplyList` | Daftar tombol quick reply |
| `buttonCarouselList` | Daftar kartu carousel |
| `sourceDocuments` | Sumber dokumen jawaban AI |
| `feedbackFormUrl` | URL form feedback |
| `components` | Komponen interaktif (`radio`, `confirmation`, `menu`) yang dipisah dari `text`. Lihat [Komponen interaktif](#komponen-interaktif) |
| `icon` | URL ikon pada bubble pesan keluar dari `sendReaction` (mis. pill menu yang di-tap), diambil dari `MenuItem.icon`. `null` untuk pesan biasa dan pesan masuk. Tidak dipulihkan dari riwayat |

`state`:

| State | Arti |
|---|---|
| `SENDING` / `SENT` / `READ` / `FAILED` | Status pesan yang kamu kirim |
| `STREAMING_FIRST` | Potongan pertama jawaban bot |
| `STREAMING` | Jawaban bot sedang mengalir |
| `GENERATED` | Jawaban bot selesai |

---

## 8. Fitur

### Kirim file

```kotlin
when (val r = chatConnector.validateFile(file)) {
    is FileValidationResult.Valid -> chatConnector.sendFile(file, Chat.Type.IMAGE)
    is FileValidationResult.Invalid -> showError(r.message)
}
```

Alasan penolakan (`FileValidationResult.Reason`):

- `RESTRICTED_CHARACTER`: nama file mengandung `;` `.` atau `%`
- `EXTENSION_NOT_ACCEPTED`: ekstensi tidak ada di `acceptFile`
- `EXCEEDS_MAX_SIZE`: lebih besar dari `maxUploadFileMb`
- `FILE_NOT_READABLE`: file tidak ada / tidak bisa dibaca

Kalau `sendFile()` menolak file, `FileValidationEvent` dan `ChatEvent(MESSAGE_SEND_FAILED)` sama-sama dikirim.

### Trigger menu

Kirim topik otomatis ke bot begitu chat tersambung:

```kotlin
chatConnector.setTriggerMenu("Info Produk A")
chatConnector.connect()
```

### Jawaban AI (streaming)

Set `streamingType = "streaming"`. Jawaban bot datang bertahap, ditandai lewat `chat.state`:

1. `STREAMING_FIRST` → potongan pertama
2. `STREAMING` → teks bertambah
3. `GENERATED` → selesai

User bisa membatalkan lewat `cancelStreaming(transactionId)`. Hasilnya datang lewat `GenerationStoppedEvent`: ganti bubble jawaban dengan `stoppedMessage` (atau teks seperti "Response not generated." kalau `null`) dan tandai "Stopped generating". Jawaban yang dihentikan tidak mengirim `GenerativeRatingEvent`.

### Rating 👍/👎

Aktifkan `enableGenerativeRating = true`.

1. Selama AI generate, SDK otomatis menangkap ID (server hanya mengisinya saat generate). Begitu jawaban selesai → `GenerativeRatingEvent`
2. Tampilkan tombol 👍/👎 pakai `generativeChatId` dari event tersebut
3. User tap → `sendGenerativeRating(generativeChatId, GenerativeRatingType.UP)`
4. Hasil di `RatingSubmittedEvent`

> `generativeChatId` **bukan** `Chat.id`. Selalu ambil dari `GenerativeRatingEvent`.

`FAILED` berarti ID tidak pernah tertangkap sampai jawaban selesai (mis. jawaban dari dialog/FAQ bukan LLM, jadi memang tidak bisa di-rating). Kalau mau coba lagi, panggil `fetchGenerativeChatId(transactionId)`, tapi server biasanya sudah mengosongkan ID setelah jawaban selesai.

Status proses generate (`QUEUEING` → `GENERATED`) juga dikirim lewat `GeneratingStatusEvent`, bisa dipakai untuk indikator "AI sedang berpikir".

Favorite: `toggleFavoriteChat(generativeChatId, true/false)` → hasil di `FavoriteToggleEvent`.

### Sumber dokumen

Set `enableShowDocumentSource = true`. Sumber ada di `chat.sourceDocuments`.

### Quick reply & reaction

Quick reply datang di `chat.quickReplyList`. Kalau `quickReply.reactionType` adalah `LIKE` / `DISLIKE`, kirim pakai `sendReaction(quickReply)`. Selain itu, kirim `quickReply.value` lewat `sendMessage()`.

### Komponen interaktif

Bot bisa menyisipkan blok JSON `{"components":[...]}` di dalam teks (biasanya di akhir). SDK memisahkannya: `chat.text` hanya berisi teks bersih, sedangkan komponennya ada di `chat.components`. **Tampilannya diurus app**; SDK hanya memberi data.

| `type` | Untuk | Field |
|---|---|---|
| `radio` | Pilih satu opsi berbentuk card | `position`, `selected`, `data[]`: `title`, `subtitle`, `description`, `payload` |
| `confirmation` | Konfirmasi Terima / Tolak | `selected` (`accept`/`reject`), `data[]`: `title`, `action` (`accept`/`reject`) |
| `menu` | Daftar fitur berbentuk pill | `data[]`: `title`, `icon` (URL gambar), `payload` (default = `title`) |
| lainnya | | Jadi `ChatComponent.Unknown(type, raw)`: JSON tetap disembunyikan dari teks, tidak dirender |

Contoh pesan dari bot:

```
Silakan pilih kartu:

{"components":[{"type":"radio","position":"vertical","selected":null,"data":[
  {"title":"Kartu Kredit Visa Platinum","subtitle":"•••• 1234","description":"Rp4.500.000,00 - Tokopedia","payload":"card:1234"}
]}]}
```

Baca di app:

```kotlin
chat.components?.forEach { c ->
    when (c) {
        is ChatComponent.Radio   -> render(c.options)   // Option: title, subtitle, description, payload
        is ChatComponent.Confirmation -> render(c.data) // ConfirmationItem: title, action (ACCEPT/REJECT)
        is ChatComponent.Menu    -> render(c.items)     // MenuItem: title, payload, icon
        is ChatComponent.Unknown -> Unit
    }
}
```

Saat user memilih, kirim **payload** ke bot dengan bubble yang menampilkan `title` (`radio` dan `menu`):

```kotlin
chatConnector.sendReaction(option.toQuickReply())   // Option / MenuItem sama-sama punya toQuickReply()
// Untuk MenuItem, ikon pill ikut dibawa: bubble user yang dihasilkan punya chat.icon = item.icon
```

`confirmation` **berbeda**: klik tidak mengirim pesan chat (tidak ada bubble user). App memanggil:

```kotlin
chatConnector.sendConfirmation(item.action)   // ConfirmationAction.ACCEPT / REJECT
```

SDK akan hit endpoint konfirmasi dengan body `accept` / `reject` (selalu bahasa Inggris, apa pun teks tombolnya). **Endpoint belum tersedia**, jadi saat ini fungsi tersebut belum melakukan apa-apa dan tidak mengirim event error. UI sebaiknya mengunci kedua tombol (abu-abu) begitu salah satu diklik.

```json
{"components":[{"type":"confirmation","data":[
  {"title":"Tolak","action":"reject"},
  {"title":"Terima","action":"accept"}
]}]}
```

Item dengan `action` selain `accept` / `reject`, atau tanpa `title`, dilewati.

Catatan:

- Teks yang berisi koma atau multi-baris **tidak cocok** memakai format `{replies:...}`; pakai komponen di atas.
- Blok yang belum lengkap (jawaban masih streaming) disembunyikan dari teks, jadi JSON mentah tidak sempat tampil.
- Blok yang bukan JSON valid dibiarkan apa adanya di teks.
- Dipakai juga saat memuat riwayat (hanya pesan bot).
- `selected` hanya terisi kalau backend mengirimnya. Status "sudah dipilih" di UI sample app bersifat lokal dan **tidak dipulihkan** saat riwayat dimuat ulang.
- Pesan user berisi payload (mis. `card:1234`) tersimpan di server, jadi muncul apa adanya di riwayat.
- Ikon `menu` harus URL `https://` yang bisa dijangkau device. PNG/WebP lebih aman daripada SVG.

### Handover ke agent

`HandoverEvent.toHumanAgent == true` artinya chat sudah dipegang agent manusia (nama & avatar ada di event).
Event ini hanya dikirim **sekali** saat transisi. Kalau UI baru dibuka setelahnya, cek `isHandedOverToAgent()`.

Kalau `enableChatQueue = true`, posisi antrian datang lewat `QueueEvent`.

### Riwayat chat

Method di bawah berjalan sendiri dan tidak butuh `enableChatHistory`. Flag itu hanya mengatur apakah chat dari tiket yang masih terbuka dimuat otomatis saat connect.

```kotlin
chatConnector.getHistoryList(count = 5)
chatConnector.getTicketHistory(ticketNumber)
chatConnector.deleteHistoryItem(ticketNumber)
```

"Lihat lebih banyak": cek `HistoryListEvent.hasMore`, lalu panggil `getHistoryList()` lagi dengan `count` yang lebih besar (endpoint tidak punya paging).

### Chat baru

```kotlin
chatConnector.startNewChat()
```

Panggil **sebelum** membersihkan tampilan chat lokal. Ini mereset kontak dan menutup ticket lama di server, supaya pesan berikutnya tidak nyambung ke ticket sebelumnya.

---

## 9. Lifecycle

### Retry dan reconnect

Semua retry di SDK dibatasi **3x**: connect awal, reconnect setelah koneksi putus, ulang saat `401`, klaim ID rating, dan error polling status.

- Kalau connect gagal atau WebSocket putus, SDK otomatis mencoba lagi (jeda 1s, 2s, 4s) dan mengirim `ConnectRetryEvent` sebelum tiap percobaan. Selama itu `ConnectEvent` `FAILED`/`CLOSE` **ditahan**.
- Berhasil → `ConnectEvent` `SUCCESS`, lalu chat dari tiket yang belum di-close dimuat ulang (kalau `enableChatHistory = true`), jadi pesan yang sempat terlewat muncul lagi.
- Semua percobaan habis → `ConnectEvent` `FAILED` (pesannya menyebut jumlah percobaan) lalu `CLOSE`. Setelah itu app harus memanggil `connect()` lagi.
- `dispose()` tidak memicu reconnect. Memanggil `connect()` memulai hitungan percobaan dari nol.
- Pesan chat yang gagal terkirim (`MESSAGE_SEND_FAILED`) tidak di-retry otomatis.

### Penyebab koneksi gagal

`ConnectEvent` (status `FAILED`) dan `ConnectRetryEvent` membawa `failureReason` dan `httpCode` supaya app bisa memilih pesan untuk end user tanpa membaca teks error mentah. Teks aslinya tetap ada di `message` / `reason` untuk log.

| `ConnectFailureReason` | Arti | Contoh pesan ke user |
|---|---|---|
| `NO_INTERNET` | Tidak ada jaringan / DNS gagal resolve host | "Periksa koneksi internet Anda" |
| `SERVER_UNREACHABLE` | Host ada tapi tidak terjangkau: koneksi ditolak, timeout, soket putus (biasanya channel mati) | "Layanan sedang tidak dapat dijangkau" |
| `SERVER_ERROR` | Server menjawab HTTP 5xx | "Sistem sedang dalam pemeliharaan" |
| `UNAUTHORIZED` | HTTP 401 / 403 | "Sesi tidak valid" |
| `UNKNOWN` | Tidak terklasifikasi | Tampilkan `message` |

Klasifikasi memakai heuristik dari jenis exception (termasuk yang dibungkus lewat `cause`), jadi `NO_INTERNET` dan `SERVER_UNREACHABLE` bisa ambigu kalau device offline total. `failureReason` bernilai `null` pada `ConnectEvent` selain `FAILED`.

```kotlin
@Subscribe(threadMode = ThreadMode.MAIN)
fun onConnect(e: ConnectEvent) {
    if (e.status == ConnectEvent.Status.FAILED) {
        val text = when (e.failureReason) {
            ConnectFailureReason.NO_INTERNET -> "Tidak ada koneksi internet"
            ConnectFailureReason.SERVER_UNREACHABLE -> "Layanan tidak dapat dijangkau"
            ConnectFailureReason.SERVER_ERROR -> "Sistem sedang dalam pemeliharaan"
            ConnectFailureReason.UNAUTHORIZED -> "Sesi tidak valid"
            else -> "Gagal connect: ${e.message}"
        }
    }
}
```

### Ringkasan penggunaan

- `DolphinLiveChatFactory.create()` + `init()` → sekali, saat startup
- `getConnector()` → sekali per layar chat
- `EventBus.register` → `onCreate`/`onStart`, `unregister` → `onDestroy`/`onStop`
- `dispose()` → **wajib** dipanggil saat layar chat ditutup, atau saat user keluar dari percakapan
- Pakai `ThreadMode.MAIN` di handler yang update UI
- Jangan izinkan user mengirim pesan baru saat bot masih menjawab; SDK tidak memblokirnya (lihat [TECHNICAL.md 8.11](docs/TECHNICAL.md#811-satu-giliran-per-percakapan))

---

## 10. ProGuard / R8

Rule untuk SDK **dan** library yang ada di dalamnya sudah dibawa AAR (`proguard.txt`), jadi **tidak perlu** menambah rule apa pun di aplikasi kamu. Sudah diuji dengan app release (R8 minify) yang `proguard-rules.pro`-nya kosong: connect, kirim/terima, streaming jawaban AI, dan rating berjalan.

Rule itu antara lain menjaga:

- method `@Subscribe` di app (dipanggil lewat refleksi; tanpa rule ini R8 membuangnya dan event tidak pernah sampai);
- generic signature tipe return Retrofit (`Single<...>`); tanpa ini muncul `Single return type must be parameterized`.

Kalau di release build ada crash atau response gagal ter-parse sementara debug normal, sementara tambahkan ini di `proguard-rules.pro` aplikasi dan kabari tim SDK:

```
-keep class com.imi.dolphin.livechat.** { *; }
```

(Rule itu ikut menjaga semua library di dalam AAR, karena semuanya sudah digeser ke bawah `com.imi.dolphin.livechat`.)

---

## 11. Build SDK

```
git clone ssh://git@jupiter.3dolphinsocial.com:2022/3dolphins/dolphin-sdk/imi-dolphin-livechat-kotlin.git
cd imi-dolphin-livechat-kotlin
./gradlew singleAar
```

| Task | Output | Isi |
|---|---|---|
| `./gradlew singleAar` | `build/outputs/aar-single/dolphin-livechat-single-<yyMMdd-HHmm>.aar` | **AAR tunggal untuk client**: SDK + library (package digeser) + rule R8 + lisensi/SBOM |
| `./gradlew assembleRelease` | `build/outputs/aar/dolphin-livechat-release-<yyMMdd-HHmm>.aar` | AAR biasa, tanpa library (lihat [1.d](#d-alternatif-aar-biasa--dependency-terpisah)) |

Cara kerja `singleAar`: library pihak ketiga digabung ke `classes.jar` dan package-nya digeser ke `com.imi.dolphin.livechat.shaded.*` (EventBus ke `com.imi.dolphin.livechat.eventbus`, STOMP ke `com.imi.dolphin.livechat.shaded.stomp`), lalu rule R8 dan `legal/` ikut dimasukkan.

> **Update versi library?** Perbarui juga `legal/THIRD_PARTY_NOTICES.txt` dan `legal/sbom.cdx.json`. Task `singleAar` sengaja **gagal** kalau ada library yang di-embed tapi belum tercatat di SBOM.

> Cap waktu di nama file diambil saat konfigurasi Gradle. Kalau configuration cache aktif, cap bisa basi dan menimpa file lama. Untuk `assembleRelease`, build dengan `--no-configuration-cache` lalu cek waktu modifikasi AAR-nya. Task `singleAar` sudah otomatis menonaktifkan configuration cache.

Unit test: `./gradlew testDebugUnitTest`

Regression lengkap sebelum rilis (unit test, build AAR tunggal, verifikasi isi AAR, scan CVE, app uji tanpa dependency, uji di HP):

```
tools/regression.sh
```

Langkah dan uji manualnya: [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md). Hasil scan CVE terakhir: [docs/CVE_SCAN.md](docs/CVE_SCAN.md).

Bug / pertanyaan (khusus developer 3Dolphins): [GitLab Issues](https://jupiter.3dolphinsocial.com/3dolphins/dolphin-sdk/imi-dolphin-livechat-kotlin/issues)

## Lisensi

Apache License 2.0. Copyright (c) 2016-present, 3Dolphins Contributors.
