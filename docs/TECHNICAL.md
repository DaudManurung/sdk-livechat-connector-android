# Dolphin LiveChat SDK: Dokumentasi Teknis

Referensi teknis untuk developer yang mengintegrasikan atau memelihara SDK. Untuk instalasi, quick start, dan tabel konfigurasi ringkas, lihat [README](../README.md). Dokumen ini fokus ke **fungsi apa yang dipakai untuk kebutuhan apa**, event yang dihasilkan, dan perilaku internal yang perlu diketahui.

## Daftar isi

1. [Arsitektur](#1-arsitektur)
2. [Istilah penting](#2-istilah-penting)
3. [Siklus koneksi](#3-siklus-koneksi)
4. [Referensi fungsi](#4-referensi-fungsi)
5. [Panduan per kebutuhan](#5-panduan-per-kebutuhan)
6. [Referensi event](#6-referensi-event)
7. [Referensi model](#7-referensi-model)
8. [Perilaku penting](#8-perilaku-penting)
9. [Pemetaan endpoint](#9-pemetaan-endpoint)
10. [Error dan troubleshooting](#10-error-dan-troubleshooting)
11. [Batasan yang diketahui](#11-batasan-yang-diketahui)

---

## 1. Arsitektur

```
App ──► DolphinLiveChat (init, getConnector)
          │
          ▼
        ChatConnector  ──────────────►  StompConnector (internal)
        (kontrak publik)                 ├─ REST   (Retrofit/OkHttp)  → token, riwayat, rating, cancel, upload, dll.
                                         ├─ STOMP  (WebSocket)        → kirim/terima pesan realtime
                                         └─ Parser (ChatParser, ChatHistoryParser) → payload server → model `Chat`
          ▲
          │  hasil SEMUA operasi datang sebagai event (EventBus), bukan return value
App ◄─────┘
```

- **Fungsi `ChatConnector` tidak mengembalikan hasil** (kecuali `validateFile` dan `isHandedOverToAgent`). Hasilnya dikirim sebagai event lewat **EventBus**.
- Pesan chat lewat **STOMP/WebSocket** (payload dienkripsi AES-CBC dengan kunci turunan `clientSecret` + `access_token`). Operasi lain (riwayat, rating, cancel, upload) lewat **REST**.
- Hasil operasi asinkron (koneksi, riwayat, rating, dll.) diposting dari main thread. Event yang diposting langsung oleh fungsinya sendiri (bubble pesan keluar di `sendMessage`, penolakan file di `sendFile`) memakai **thread pemanggil**, jadi panggil fungsi itu dari main thread (lihat [6.2](#62-urutan-event-pesan)). Pakai `@Subscribe(threadMode = ThreadMode.MAIN)` untuk handler yang menyentuh UI.

### Distribusi: AAR tunggal

Untuk client, SDK dikirim sebagai satu AAR (`./gradlew singleAar`). Library pihak ketiga digabung ke dalamnya dan package-nya digeser (relocation):

| Library asli | Package di dalam AAR |
|---|---|
| OkHttp, Okio, Retrofit, Gson, RxJava, Reactive Streams, Timber | `com.imi.dolphin.livechat.shaded.*` (internal, jangan dipakai app) |
| EventBus (`org.greenrobot.eventbus`) | `com.imi.dolphin.livechat.eventbus` (**bagian API publik**: `EventBus`, `Subscribe`, `ThreadMode`) |
| StompProtocolAndroid (`ua.naiksoftware.stomp`, salinan source yang dimodifikasi, MIT) | `com.imi.dolphin.livechat.shaded.stomp` (internal) |

Satu-satunya yang diasumsikan ada di app adalah Kotlin stdlib dan framework Android. Ini diverifikasi dengan app uji yang hanya berisi AAR tunggal (classpath: `kotlin-stdlib` saja, release dengan R8 minify, rule app kosong): connect, kirim/terima, streaming jawaban AI, dan rating berjalan, dan classloader app tidak melihat satu pun library asli.

### Komponen publik

| Komponen | Fungsi |
|---|---|
| `DolphinLiveChatFactory.create()` | Membuat instance `DolphinLiveChat` |
| `DolphinLiveChat` | `init(DolphinCore)` sekali saat startup, `getConnector(profile, context)` per layar chat |
| `ChatConnector` | Semua operasi chat (bab 4) |
| `DolphinCore` | Konfigurasi global (client, URL, flag fitur) |
| `DolphinProfile` | Identitas user |

> `DolphinLiveChatConnector` (interface `connect(profile)`) ada di source tapi **tidak dipakai** dan tidak punya implementasi. Abaikan.

---

## 2. Istilah penting

| Istilah | Arti |
|---|---|
| **socialId / contact** | Identitas user di server: `<phoneNumber>-<username>`. `phoneNumber` dinormalisasi ke `62...` oleh SDK. Satu socialId = satu contact |
| **ticket** | Satu percakapan di server. Selama statusnya bukan `Closed`, percakapan itu "masih terbuka" dan akan dimuat ulang saat connect |
| **ticketNumber** | ID ticket, dipakai oleh `getTicketHistory` dan `deleteHistoryItem` |
| **transactionId** | ID satu pesan. Untuk balasan bot, semua chunk streaming satu jawaban memakai transactionId yang sama. Jadi `Chat.id` jawaban bot = transactionId-nya |
| **sessionToken** | Token sesi: `md5(username + email + phoneNumber + uid)`. Hanya valid selama koneksi sesi hidup |
| **generativeChatId** | ID rating untuk satu jawaban AI. **Bukan** `Chat.id`. Hanya didapat lewat `GenerativeRatingEvent` |
| **tier jawaban** | Bot menjawab berurutan: **DIALOG → FAQ → LLM**. Hanya jawaban **LLM** yang bisa di-rating dan punya state streaming |

---

## 3. Siklus koneksi

```
connect()
  └─ token valid? ── tidak ─► oauth/token (password) ─► oauth/token (refresh)
  └─ multiSession? ── ya ──► GET /uid
  └─ buka WebSocket + STOMP (heartbeat 25s)
        ├─ OPENED ─► ConnectEvent(SUCCESS)
        │            ├─ enableChatHistory ─► restore chat tiket terbuka ─► ChatHistoryEvent
        │            └─ enableChatQueue   ─► QueueEvent (sekali)
        └─ gagal / putus ─► retry otomatis (maks 3x) ─► ConnectRetryEvent
                              └─ habis ─► ConnectEvent(FAILED) lalu ConnectEvent(CLOSE)
```

### Aturan retry dan reconnect

Semua retry di SDK dibatasi **`MAX_RETRIES = 3`**.

| Situasi | Perilaku |
|---|---|
| Connect pertama gagal (STOMP error, heartbeat gagal, gagal ambil token) | Retry 3x, jeda 1s → 2s → 4s |
| Koneksi putus setelah pernah tersambung | **Auto-reconnect**, aturan sama (3x, 1s → 2s → 4s) |
| Selama retry | `ConnectRetryEvent` dikirim sebelum tiap percobaan. `ConnectEvent` `FAILED`/`CLOSE` **ditahan** |
| Berhasil | `ConnectEvent(SUCCESS)`, lalu restore chat (kalau `enableChatHistory`) |
| Semua percobaan habis | `ConnectEvent(FAILED, message = "... (gagal setelah 3 kali percobaan ulang)")` lalu `ConnectEvent(CLOSE)` |
| `connect()` dipanggil app | Hitungan retry mulai dari nol |
| `dispose()` dipanggil app | Tidak memicu reconnect |

Retry lain yang ikut 3x: ulang request saat `401`, klaim `generativeChatId`, dan error polling `generating/status`.

Tidak termasuk retry: pesan chat yang gagal terkirim (`MESSAGE_SEND_FAILED`) **tidak** dikirim ulang otomatis, dan polling `chat_id` (maks 60 kali) serta polling status (maks 90 kali) adalah jendela waktu, bukan retry.

---

## 4. Referensi fungsi

Semua fungsi ada di `ChatConnector`, kecuali yang disebut lain. Semuanya asinkron.

### 4.1 Setup

| Fungsi | Keterangan |
|---|---|
| `DolphinLiveChat.init(core: DolphinCore)` | Panggil **sekali** saat startup |
| `DolphinLiveChat.getConnector(profile: DolphinProfile, context: Context): ChatConnector` | Buat connector. Satu connector per layar chat |

### 4.2 Koneksi

| Fungsi | Hasil (event) | Catatan |
|---|---|---|
| `connect()` | `ConnectEvent`, `ConnectRetryEvent`, lalu `ChatHistoryEvent`/`QueueEvent` sesuai flag | Boleh dipanggil ulang setelah `FAILED`/`CLOSE`, hitungan retry di-reset |
| `dispose()` | – | Putus koneksi dan buang semua resource. Panggil di `onDestroy`/saat keluar chat. Tidak memicu reconnect |
| `isHandedOverToAgent(): Boolean` | return langsung | `true` kalau chat sedang dipegang agent manusia |
| `setTriggerMenu(menu: String, showTriggerMenu: Boolean = true)` | – | **Harus sebelum `connect()`**. Dikirim otomatis ke bot begitu sesi terbentuk |

### 4.3 Kirim pesan

| Fungsi | Hasil (event) | Catatan |
|---|---|---|
| `sendMessage(message: String)` | `ChatEvent` (lihat [6.2](#62-urutan-event-pesan)) | Kirim teks |
| `sendReaction(quickReply: QuickReply)` | `ChatEvent` | Kirim `quickReply.value` ke bot. Bubble keluar menampilkan `label`, atau emoji 👍/👎 kalau reaksi like/dislike |
| `sendConfirmation(action: ConfirmationAction)` | Tidak ada | Pilihan komponen `confirmation`: hit endpoint konfirmasi dengan body `accept` / `reject` (bukan pesan chat, tanpa bubble user). **Endpoint belum tersedia: fungsi ini sengaja kosong** dan tidak mengirim event error |
| `validateFile(file: File): FileValidationResult` | return langsung | Cek file tanpa mengirim |
| `sendFile(file: File, type: Chat.Type)` | `ChatEvent`, `FileValidationEvent` kalau ditolak | `type`: `IMAGE`, `DOCUMENT`, `AUDIO`, `VIDEO`. Validasi dilakukan sendiri, upload via REST, lalu dikirim via STOMP |

### 4.4 Riwayat dan chat baru

| Fungsi | Hasil (event) | Catatan |
|---|---|---|
| `getHistoryList(count: Int = 5)` | `HistoryListEvent` (`items`, `hasMore`) | Daftar tiket (ringkasan, **tanpa isi pesan**). Endpoint tanpa paging: untuk "lihat lebih banyak" panggil lagi dengan `count` lebih besar |
| `getTicketHistory(ticketNumber: String)` | `ChatHistoryEvent` (`chatList`) | Isi pesan satu tiket, terurut naik berdasarkan `createdAt` |
| `deleteHistoryItem(ticketNumber: String)` | `HistoryDeleteEvent` | Hapus satu riwayat |
| `startNewChat()` | `NewChatEvent` | Reset contact (`clear/contact`) lalu tutup tiket (`close`). Panggil **sebelum** membersihkan tampilan chat lokal |

### 4.5 Jawaban AI (streaming, rating, favorite, cancel)

| Fungsi | Hasil (event) | Catatan |
|---|---|---|
| `cancelStreaming(transactionId: String)` | `GenerationStoppedEvent` | Hentikan jawaban AI yang sedang generate. `transactionId` = `Chat.id` jawaban bot |
| `fetchGenerativeChatId(transactionId: String)` | `GenerativeRatingEvent` | Normalnya otomatis. Panggil manual hanya untuk retry; server biasanya sudah mengosongkan ID setelah jawaban selesai, jadi jarang berhasil |
| `sendGenerativeRating(generativeChatId: String, rating: GenerativeRatingType, feedback: String? = null)` | `RatingSubmittedEvent` | `rating`: `UP`, `DOWN`, `NONE` (hapus rating) |
| `toggleFavoriteChat(generativeChatId: String, isFavorite: Boolean)` | `FavoriteToggleEvent` | |

---

## 5. Panduan per kebutuhan

### 5.1 Ambil riwayat percakapan

Ada dua langkah, dan dua event berbeda:

```kotlin
// 1. Daftar tiket (ringkasan)
chatConnector.getHistoryList(count = 10)

@Subscribe(threadMode = ThreadMode.MAIN)
fun onHistoryList(e: HistoryListEvent) {
    if (e.status != Status.SUCCESS) return showError(e.message)
    // e.items: List<HistoryItem> (ticketNumber, firstMessageDate, ticketStatus, topicMessage, agentAssigned)
    // e.hasMore: masih ada yang belum terambil
}

// 2. Isi pesan satu tiket (misal saat user memilih item)
chatConnector.getTicketHistory(item.ticketNumber)

@Subscribe(threadMode = ThreadMode.MAIN)
fun onChatHistory(e: ChatHistoryEvent) {
    if (e.status != Status.SUCCESS) return showError(e.message)
    // e.chatList: List<Chat?> terurut dari lama ke baru
}
```

Hapus satu riwayat: `deleteHistoryItem(ticketNumber)` → `HistoryDeleteEvent`.

> `ChatHistoryEvent` dipakai juga oleh **restore otomatis saat connect** (5.2). App perlu membedakan keduanya sendiri, misalnya dengan flag "sedang membuka panel riwayat".

### 5.2 Muat ulang chat yang belum di-close saat connect

Aktifkan `DolphinCore(enableChatHistory = true)`. Tidak perlu memanggil fungsi apa pun:

1. Setelah `ConnectEvent(SUCCESS)`, SDK mengambil daftar tiket, memilih tiket terbuka paling baru (status selain `Closed`), lalu mengambil isinya.
2. Hasilnya datang sebagai `ChatHistoryEvent`. Kalau tidak ada tiket terbuka, `chatList` kosong. Kalau gagal, `status = FAILED` dan `message` terisi.

Setelah `startNewChat()` (tiket ditutup), restore berikutnya kosong.

Penting saat **reconnect**: `ChatHistoryEvent` berisi seluruh tiket terbuka, termasuk pesan yang sudah tampil dari sesi live. Id pesan user sama di kedua sumber, tetapi balasan dialog dari riwayat memakai `ticket.id` sebagai `Chat.id` (transactionId-nya kosong), sedangkan versi live memakai id lain. Kalau UI menambahkan hasil restore ke list yang sudah berisi, balasan dialog bisa tampil ganda. Lebih aman **mengganti** isi chat dengan hasil restore.

### 5.3 Mulai chat baru

```kotlin
chatConnector.startNewChat()   // sebelum membersihkan UI lokal

@Subscribe(threadMode = ThreadMode.MAIN)
fun onNewChat(e: NewChatEvent) { /* SUCCESS → boleh bersihkan UI */ }
```

`clear/contact` yang gagal dianggap **non-fatal** (hanya di-log), jadi `NewChatEvent(SUCCESS)` bisa muncul walau server menolak `clear`. Hasil akhirnya tetap dicek lewat restore berikutnya.

### 5.4 Kirim file

```kotlin
when (val r = chatConnector.validateFile(file)) {          // opsional, sendFile sudah validasi sendiri
    is FileValidationResult.Valid -> chatConnector.sendFile(file, Chat.Type.IMAGE)
    is FileValidationResult.Invalid -> showError(r.message) // r.reason: lihat tabel di 7.5
}
```

Kalau `sendFile` menolak file: `FileValidationEvent(reason, message, fileName)` **dan** `ChatEvent(MESSAGE_SEND_FAILED, errorMessage = message)`.

### 5.5 Rating 👍/👎 dan favorite jawaban AI

Prasyarat: `enableGenerativeRating = true` dan `streamingType = "streaming"`.

```
jawaban LLM mulai ─► SDK menangkap generativeChatId selama generate
jawaban selesai    ─► GenerativeRatingEvent(SUCCESS, transactionId, generativeChatId)
                      → tampilkan 👍/👎 pada bubble dengan Chat.id == transactionId
user tap           ─► sendGenerativeRating(generativeChatId, UP/DOWN)
                      → RatingSubmittedEvent
```

- Tampilkan tombol **hanya** untuk jawaban yang pernah berstatus `STREAMING_FIRST`/`STREAMING`/`GENERATED` (jawaban LLM). Dialog dan FAQ tidak bisa di-rating.
- `GenerativeRatingEvent(FAILED)` = ID tidak pernah tertangkap sampai jawaban selesai.
- Jawaban yang dihentikan lewat `cancelStreaming` **tidak** mengirim `GenerativeRatingEvent`.

### 5.6 Hentikan jawaban AI

```kotlin
chatConnector.cancelStreaming(transactionId)   // Chat.id jawaban yang sedang generate

@Subscribe(threadMode = ThreadMode.MAIN)
fun onStopped(e: GenerationStoppedEvent) {
    // e.stoppedMessage != null → teks yang sudah tampil; pertahankan di bubble
    // e.stoppedMessage == null → belum ada teks; tampilkan "Response not generated."
    // tandai bubble "Stopped generating"
}
```

Server tidak mengirim pesan apa pun setelah cancel, jadi teks "Stopped generating" dirender di sisi app.

Indikator "AI sedang berpikir" bisa memakai `GeneratingStatusEvent` (`QUEUEING` → `GENERATING` → `GENERATED` / `CANCELLED`).

### 5.7 Quick reply, carousel, dan reaksi

- `Chat.type == QUICK_REPLY`: render `chat.quickReplyList`. Saat diklik panggil `sendReaction(quickReply)` (mengirim `value`, menampilkan `label`).
- `QuickReply.reactionType == LIKE/DISLIKE`: tombol survey like/dislike dari bot. Jangan dirender sebagai chip, tapi sebagai 👍/👎 yang memanggil `sendReaction(quickReply)`.
- `Chat.type == BUTTON_CAROUSEL`: render `chat.buttonCarouselList`. Tiap `ButtonAction.type` menentukan aksi (lihat 7.3). Tipe `QUICK_REPLY` berarti kirim `value` sebagai pesan dengan `sendMessage(value)`.
- Format `{replies:...}` memecah teks per koma dan regex deteksinya tidak menangkap teks multi-baris. Untuk teks yang berisi koma atau beberapa baris, pakai komponen (5.10).

### 5.8 Menangani koneksi putus

```kotlin
@Subscribe(threadMode = ThreadMode.MAIN)
fun onRetry(e: ConnectRetryEvent) {
    // tampilkan "Menyambung ulang (${e.attempt}/${e.maxAttempts})..."
    // e.afterConnected == true → koneksi yang sempat jalan lalu putus; nonaktifkan input
}

@Subscribe(threadMode = ThreadMode.MAIN)
fun onConnect(e: ConnectEvent) {
    when (e.status) {
        SUCCESS -> { /* aktifkan input; pesan yang terlewat dimuat ulang kalau enableChatHistory */ }
        FAILED  -> { /* semua percobaan habis; e.failureReason = kategori (NO_INTERNET, SERVER_UNREACHABLE, SERVER_ERROR, UNAUTHORIZED, UNKNOWN), e.httpCode kalau dari respons HTTP, e.message = teks mentah */ }
        CLOSE   -> { /* kembali ke layar awal; user bisa connect() lagi */ }
    }
}
```

### 5.9 Handover ke agent dan antrian

- `HandoverEvent(toHumanAgent = true, agentName, agentAvatar)` dikirim **sekali** saat transisi bot → agent (dan `toHumanAgent = false` saat kembali ke bot). Kalau UI dibuka setelahnya, cek `isHandedOverToAgent()`.
- `enableChatQueue = true` → `QueueEvent(queue)` dikirim **sekali** saat connect (bukan update live).

### 5.10 Komponen interaktif (radio, confirmation, menu)

Bot menyisipkan `{"components":[...]}` di dalam teks. SDK memisahkannya di `ChatParserImpl.parseTextMessage` (dan `ChatHistoryParserImpl` untuk riwayat), jadi app menerima `chat.text` bersih dan `chat.components`.

```kotlin
chat.components?.forEach { c ->
    when (c) {
        is ChatComponent.Radio   -> c.options   // title, subtitle, description, payload
        is ChatComponent.Confirmation -> c.data // title, action (ACCEPT / REJECT)
        is ChatComponent.Menu    -> c.items     // title, payload, icon
        is ChatComponent.Unknown -> Unit        // type belum dikenal; JSON sudah dibuang dari teks
    }
}
```

Saat user memilih `radio` / `menu`, kirim payload dengan label sebagai bubble:

```kotlin
chatConnector.sendReaction(option.toQuickReply())   // QuickReply(label = title, value = payload)
```

`confirmation` tidak lewat chat: panggil `chatConnector.sendConfirmation(item.action)`. Body ke endpoint adalah `ConfirmationAction.value` (`accept` / `reject`, selalu bahasa Inggris). Saat ini fungsi tersebut kosong karena endpoint belum ada; app tidak perlu menampilkan error. Kunci kedua tombol (abu-abu) di UI begitu salah satu diklik.

Alur dialog yang disarankan di backend: dialog A mengirim teks + komponen; dialog B ditrigger oleh pola payload (mis. `card:*`) dan membalas dengan teks + komponen berikutnya (mis. `confirmation` Terima/Tolak). Jangan menggabungkan semua langkah di satu respons kalau datanya tergantung pilihan user.

Format JSON dan contoh lengkap ada di README bagian **Komponen interaktif**.

---

## 6. Referensi event

Semua event dikirim lewat EventBus. Daftarkan dengan `EventBus.getDefault().register(this)`. Event berstatus memakai `Status` (`SUCCESS`, `FAILED`, `CLOSE`) kecuali dinyatakan lain; selalu cek `status` sebelum memakai datanya.

### 6.1 Daftar event

| Event | Dikirim oleh | Field |
|---|---|---|
| `ConnectEvent` | `connect()` dan perubahan koneksi | `status` (`SUCCESS`/`FAILED`/`CLOSE`), `message`, `failureReason`, `httpCode` |
| `ConnectRetryEvent` | Retry/reconnect | `attempt`, `maxAttempts`, `delayMs`, `afterConnected`, `reason`, `failureReason`, `httpCode` |
| `ChatEvent` | Pesan masuk/keluar, status pesan | `chatId`, `chat`, `status`, `type`, `errorMessage` |
| `ChatHistoryEvent` | Restore saat connect, `getTicketHistory` | `status`, `chatList`, `message` |
| `HistoryListEvent` | `getHistoryList` | `status`, `items`, `hasMore`, `message` |
| `HistoryDeleteEvent` | `deleteHistoryItem` | `status`, `ticketNumber`, `message` |
| `NewChatEvent` | `startNewChat` | `status`, `message` |
| `HandoverEvent` | Chat pindah bot ↔ agent | `toHumanAgent`, `agentName`, `agentAvatar`, `transactionId` |
| `QueueEvent` | Connect (`enableChatQueue`) | `queue` |
| `GeneratingStatusEvent` | Polling status jawaban AI | `transactionId`, `state`, `isGenerated` |
| `GenerativeRatingEvent` | Jawaban AI selesai | `status`, `transactionId`, `generativeChatId`, `message` |
| `GenerationStoppedEvent` | `cancelStreaming` / status `CANCELLED` | `transactionId`, `stoppedMessage` |
| `RatingSubmittedEvent` | `sendGenerativeRating` | `status`, `generativeChatId`, `rating`, `message` |
| `FavoriteToggleEvent` | `toggleFavoriteChat` | `status`, `generativeChatId`, `isFavorite`, `message` |
| `FileValidationEvent` | `sendFile` menolak file | `reason`, `message`, `fileName` |

Contoh isi tiap event beserta cara handle-nya ada di [EVENT_SAMPLES.md](EVENT_SAMPLES.md).

### 6.2 Urutan event pesan

Kirim teks (`sendMessage` / `sendReaction`):

| # | Event | Keterangan |
|---|---|---|
| 1 | `ChatEvent(chatId = "", chat = Chat(answer=false, state=SENDING), status=INCOMING, type=OUTGOING)` | Dikirim **sinkron** dari thread pemanggil. Dipakai untuk menampilkan bubble pesan sendiri |
| 2 | `ChatEvent(chatId = <id pesan>, status=MESSAGE_SENT, type=OUTGOING)` | Server menerima. **Bisa datang lebih dari sekali**, buat idempotent |
| 3 | `ChatEvent(chatId = <id pesan>, status=MESSAGE_READ, type=OUTGOING)` | Dibaca (jika server mengirim) |
| – | `ChatEvent(status=MESSAGE_SEND_FAILED, type=OUTGOING)` | Gagal kirim. `errorMessage` terisi untuk kegagalan file; **null** untuk kegagalan STOMP |

Balasan bot / agent:

| Event | Keterangan |
|---|---|
| `ChatEvent(chat = Chat(answer=true, ...), status=INCOMING, type=INCOMING)` | Satu kali per pesan. Untuk jawaban streaming, berkali-kali dengan `Chat.id` sama |
| `ChatEvent(chatId = <id>, status=AGENT_TYPING, type=INCOMING)` | Agent sedang mengetik |

### 6.3 Arti `status` dan `type` di `ChatEvent`

| `status` | Arti |
|---|---|
| `INCOMING` | Ada `chat` baru (cek `type`: `INCOMING` dari bot/agent, `OUTGOING` pesan kita sendiri) |
| `MESSAGE_SENT` / `MESSAGE_READ` | Status pesan kita sendiri (`chatId` = id pesan) |
| `MESSAGE_SEND_FAILED` | Pesan gagal terkirim |
| `AGENT_TYPING` | Agent mengetik |

---

## 7. Referensi model

### 7.1 `Chat`

| Field | Tipe | Keterangan |
|---|---|---|
| `id` | `String` | Pesan live: transactionId. Pesan dari riwayat: transactionId, atau `ticket.id` kalau transactionId kosong (balasan dialog) |
| `answer` | `Boolean` | `true` = dari bot/agent |
| `text` | `String?` | Isi teks. Jawaban AI bisa berisi **markdown** |
| `type` | `Chat.Type?` | `TEXT`, `IMAGE`, `DOCUMENT`, `AUDIO`, `VIDEO`, `QUICK_REPLY`, `BUTTON_CAROUSEL` |
| `state` | `Chat.State?` | Lihat 7.2 |
| `mediaLink` | `String?` | URL media (sudah memuat `access_token`) |
| `createdAt` | `Date` | Waktu pesan. Pesan live: waktu lokal saat diparse; riwayat: waktu dari server |
| `dolphinAgent` | `DolphinAgent?` | `userId`, `name`, `avatar`, `isHumanAgent` |
| `quickReplyList` | `List<QuickReply>?` | Untuk `QUICK_REPLY` |
| `buttonCarouselList` | `List<ButtonCarousel>?` | Untuk `BUTTON_CAROUSEL` |
| `feedbackFormUrl` | `String?` | URL form feedback yang ditemukan di teks (mengandung `view=widget`) |
| `sourceDocuments` | `List<ChatSourceDocument>?` | Sumber dokumen jawaban AI (butuh `enableShowDocumentSource`) |
| `components` | `List<ChatComponent>?` | Komponen interaktif yang dipisah dari `text` (7.6). `null` kalau tidak ada |
| `icon` | `String?` | Ikon bubble pesan keluar dari `sendReaction` (diisi dari `QuickReply.icon`, mis. `MenuItem.icon`). `null` untuk pesan biasa dan seluruh pesan masuk. **Tidak dipulihkan dari riwayat** |

### 7.2 `Chat.State`

| State | Arti |
|---|---|
| `SENDING` | Pesan kita sedang dikirim (bubble lokal) |
| `SENT` / `READ` / `FAILED` | Status pesan kita. Pesan dari riwayat selalu `SENT` |
| `STREAMING_FIRST` | Chunk pertama jawaban AI. Di backend saat ini isinya placeholder "Generative AI sedang dalam proses.." |
| `STREAMING` | Chunk jawaban AI. **Kumulatif**: setiap chunk berisi seluruh teks sejauh ini |
| `GENERATED` | Jawaban AI selesai |
| `null` | Pesan non-streaming (dialog, FAQ). **Tidak bisa di-rating** |

### 7.3 `QuickReply`, `ButtonCarousel`, `ButtonAction`

`QuickReply(label, value, shown, reactionType, icon)`: `reactionType` = `NONE`, `LIKE`, `DISLIKE`. `icon` (URL, opsional) tidak dikirim ke server; hanya dibawa ke bubble user sebagai `Chat.icon`. `LIKE`/`DISLIKE` ditentukan dari `value` yang diawali `{like-survey:` / `{dislike-survey:`.

`ButtonCarousel(id, pictureLink, title, subTitle, buttonValues, buttonActions, isShown)`.

`ButtonAction(name, value, type)`, dengan `ButtonActionType` ditentukan otomatis dari `value`:

| Kondisi `value` | `type` |
|---|---|
| Mengandung tag HTML | `HTML` |
| Bukan URL | `QUICK_REPLY` (kirim `value` sebagai pesan) |
| Mengandung `form.client` | `FORM` |
| Mengandung `payment.client` | `PAYMENT` |
| Mengandung `think.3dolphins.ai` | `THINK` |
| Mengandung `view=widget` | `WIDGET` |
| URL lain | `DEEPLINK` |

### 7.4 `HistoryItem`, `ChatSourceDocument`, `GenerativeRatingType`

| Model | Field |
|---|---|
| `HistoryItem` | `ticketNumber`, `firstMessageDate` (epoch ms), `ticketStatus` (mis. `Closed`), `topicMessage`, `agentAssigned` |
| `ChatSourceDocument` | `id`, `title`, `filePath`, `downloadable`, `url` |
| `GenerativeRatingType` | `NONE`, `UP`, `DOWN` |

### 7.5 `FileValidationResult`

`Valid`, atau `Invalid(reason, message)`. `reason`:

| Reason | Penyebab |
|---|---|
| `FILE_NOT_READABLE` | File tidak ada / tidak bisa dibaca |
| `RESTRICTED_CHARACTER` | Nama file memuat `;` atau `%` (titik pada nama/ekstensi diabaikan oleh pengecekan ini) |
| `EXTENSION_NOT_ACCEPTED` | Ekstensi tidak ada di `acceptFile` (format `"jpg,png,pdf"`, titik di depan boleh) |
| `EXCEEDS_MAX_SIZE` | Melebihi `maxUploadFileMb` (1 MB = 1.000.000 byte). Pesan memakai `maxUploadMessage` |

### 7.6 `ChatComponent`, `ConnectFailureReason`

| Model | Field |
|---|---|
| `ChatComponent.Radio` | `position`, `selected`, `options: List<Option>`; `Option(title, subtitle, description, payload)` |
| `ChatComponent.Confirmation` | `selected: ConfirmationAction?`, `data: List<ConfirmationItem>`; `ConfirmationItem(title, action)` |
| `ConfirmationAction` | `ACCEPT("accept")`, `REJECT("reject")`; `value` = nilai yang dikirim ke endpoint |
| `ChatComponent.Menu` | `items: List<MenuItem>`; `MenuItem(title, payload, icon)` |
| `ChatComponent.Unknown` | `type`, `raw` (JSON komponen apa adanya) |
| `ConnectFailureReason` | `NO_INTERNET`, `SERVER_UNREACHABLE`, `SERVER_ERROR`, `UNAUTHORIZED`, `UNKNOWN` |

`Option` dan `MenuItem` punya `toQuickReply()` untuk dipakai dengan `sendReaction`. `MenuItem.toQuickReply()` ikut membawa `icon`, sehingga bubble user dari pill yang di-tap punya `Chat.icon`. `ConfirmationItem` tidak punya, karena tidak dikirim sebagai pesan chat.

---

## 8. Perilaku penting

### 8.1 Nomor telepon dinormalisasi

`phoneNumber` otomatis diubah: `0812...` → `62812...`, `+62...` → `62...`; spasi, `-`, `(`, `)`, `.` dibuang. Format `62...` dan kode negara lain tidak diubah. Ini memengaruhi socialId dan `sessionToken`, jadi user yang sama di web dan mobile jatuh ke contact yang sama. Mengganti format nomor user yang sudah ada akan membuat contact baru.

### 8.2 Penangkapan ID rating (kenapa tidak langsung setelah jawaban)

Server hanya mengisi `generativeChatId` **selama AI generate**; begitu jawaban selesai, ID itu kosong lagi. Karena itu SDK:

1. Saat chunk streaming pertama datang, mulai polling ID tiap 1 detik (maks 60 kali) dan menyimpannya per transactionId.
2. Mendeteksi selesai lewat polling `generating/status` (tiap 1 detik, maks 90 kali). Cadangan: tidak ada chunk baru selama `generativeStreamIdleTimeoutMs` (chunk pertama diberi 5x lipat).
3. Setelah selesai, baru mengirim `GenerativeRatingEvent`. Kalau ID belum pernah tertangkap, dicoba satu kali terakhir, dan bila kosong → `FAILED`.

### 8.3 Cancel jawaban AI

`cancelStreaming` mengambil `ticketNumber` aktif, lalu memanggil `generating/cancel` dengan `stoppedMessage` (teks chunk `STREAMING` terakhir) atau `stoppedBeforeGenerate=true` kalau belum ada teks selain placeholder. Status server sesudahnya `CANCELLED`. Dihentikan → tidak ada `GenerativeRatingEvent`.

### 8.4 Restore chat dan tiket `Closed`

Restore memakai daftar tiket untuk mencari yang berstatus bukan `Closed`. Endpoint lama `/webchat/conversation` **tidak dipakai lagi** karena tetap mengembalikan pesan tiket yang sudah di-close tanpa penanda.

### 8.5 Token

- `access_token`: `oauth/token` (password grant) lalu refresh grant. Kalau kedaluwarsa, operasi REST memperbaruinya otomatis sebelum jalan.
- `sessionToken`: `md5(username + email + phoneNumber + uid)`, dikirim sebagai `token` di hampir semua request REST dan menentukan topic STOMP. Hanya valid selama koneksi sesi hidup, jadi request REST bertoken sesi **tidak bisa** dipanggil tanpa koneksi aktif.

### 8.6 Logging

Default-nya **tidak ada data sensitif yang ditulis ke Logcat**.

| Sumber log | Aktif kalau | Isi |
|---|---|---|
| HTTP (OkHttp) | `enableNetworkLogging = true` | Request/response level `BODY`. Header `Authorization`, `Cookie`, `Set-Cookie` di-redact, tetapi **token di body/query tetap terlihat**. Tag `okhttp.OkHttpClient`, atau ke `networkLogger` kalau diisi |
| Log internal SDK (Timber) | `enableDebugLog = true` | Alur koneksi, metadata pesan (id, type, state). Tidak mencetak isi chat, token, maupun URL WebSocket berisi token |
| Library STOMP | selalu | Hanya `Send STOMP frame` / `Receive STOMP frame`, **tanpa** header dan payload |

- Aktifkan `enableNetworkLogging` dan `enableDebugLog` **hanya di build debug** (mis. `BuildConfig.DEBUG`).
- Pada AAR tunggal, Timber yang dipakai SDK sudah digeser, jadi log SDK tidak bisa dimatikan lewat `Timber.uprootAll()` milik app. Pengendaliannya hanya lewat `enableDebugLog`.
- `DolphinCore.toString()` menyembunyikan `clientSecret` dan `basicToken`.

### 8.7 Pemisahan komponen dari teks

`ChatComponentParser.split(raw)`:

- Mencari `{"components":` di teks, lalu menelusuri kurung kurawal sampai seimbang. Penelusuran memperhatikan string dan escape, jadi `{` / `}` di dalam nilai JSON tidak merusak batas blok. Bukan regex.
- Blok lengkap → di-parse jadi `ChatComponent`, lalu dibuang dari teks (hasil di-`trim`).
- Blok **belum ketutup** (jawaban masih streaming) → bagian dari `{` ke belakang dibuang dari teks, komponen kosong. Teks sebelum `{` tetap tampil.
- JSON tidak valid → teks dibiarkan apa adanya.
- Item tanpa `title` atau `payload` dilewati (`menu`: `payload` default ke `title`, `title` tetap wajib).
- Pada riwayat, hanya pesan bot (`answer = true`) yang di-split.

### 8.8 Klasifikasi penyebab koneksi gagal

`ConnectFailureClassifier.classify(error)` menelusuri rantai `cause` (OkHttp membungkus error WebSocket sebagai `Exception(t)`):

| Exception / kondisi | `ConnectFailureReason` |
|---|---|
| `UnknownHostException` | `NO_INTERNET` |
| `ConnectException`, `SocketTimeoutException`, `NoRouteToHostException`, `SocketException` | `SERVER_UNREACHABLE` |
| `HttpException` 401 / 403 | `UNAUTHORIZED` |
| `HttpException` 5xx | `SERVER_ERROR` |
| Pesan `Expected HTTP 101 response but was 'NNN ...'` (WebSocket upgrade ditolak) | Dipetakan dari NNN seperti di atas, `httpCode` terisi |
| Heartbeat gagal, koneksi ditutup | `SERVER_UNREACHABLE` |
| Lainnya | `UNKNOWN` |

---

### 8.9 Format teks balasan: markdown dan link

`chat.text` dikirim apa adanya dari backend (setelah blok komponen dipisahkan). SDK **tidak** merender atau memproses markdown maupun link, jadi tampilannya sepenuhnya tugas app.

| Yang dikirim backend | Hasil jika app hanya memakai renderer markdown dasar | Saran |
|---|---|---|
| `**tebal**`, list `1. ...`, paragraf | Dirender sebagai markdown | Pakai renderer markdown (mis. Markwon di Android) |
| `[teks](https://contoh.id)` | Jadi link yang bisa diklik | Aman dipakai backend |
| `https://contoh.id` atau `www.contoh.id` (URL polos) | **Tidak** jadi link, tampil sebagai teks biasa | App perlu *linkify* (mis. plugin Linkify di Markwon, `Linkify.WEB_URLS`) |
| `contoh.id/abc` (tanpa `http`/`www`) | **Tidak dijamin** terdeteksi: bergantung pada pengenalan domain oleh `Linkify` Android | Kirim `[contoh.id/abc](https://contoh.id/abc)` supaya hasilnya pasti |

Catatan:

- Baris baru: satu `\n` di markdown standar biasanya digabung jadi spasi. Kalau app ingin tiap `\n` jadi baris baru, aktifkan opsi soft-break-jadi-newline di renderer (di Markwon: `SoftBreakAddsNewLinePlugin`), atau backend memakai paragraf terpisah.
- Saat linkify, batasi ke URL web saja (`WEB_URLS`). Mengaktifkan deteksi nomor telepon membuat angka seperti `Rp25.000,00` ikut jadi link.
- Link yang diklik biasanya membuka browser lewat `Intent.ACTION_VIEW`. Pastikan URL diawali skema (`https://`); `www.` saja perlu dilengkapi renderer.
- Jawaban AI streaming mengirim teks kumulatif, jadi link bisa tampil terpotong sementara (mis. `https://con`) sampai chunk berikutnya datang. Itu sementara, bukan kesalahan data.

### 8.10 Keamanan

**Yang dijaga SDK:**

| Aspek | Perilaku |
|---|---|
| Transport | `channelUrl` wajib `https://` (koneksi realtime otomatis `wss://`). `http://` ditolak saat `DolphinCore` dibuat, kecuali `allowInsecureHttp = true` (khusus development) |
| Validasi sertifikat | Memakai validasi TLS bawaan Android. SDK tidak memasang `TrustManager` atau `HostnameVerifier` sendiri |
| Certificate pinning | Opsional lewat `certificatePins` (format `sha256/<base64>`), berlaku untuk REST dan WebSocket ke host `channelUrl`. Pin salah = koneksi ditolak (`SSLPeerUnverifiedException`). Sertakan pin cadangan |
| Enkripsi pesan | Field pesan dienkripsi AES sebelum dikirim lewat STOMP. **Gagal tertutup**: kalau enkripsi gagal, pesan **tidak** dikirim dan app menerima `ChatEvent(MESSAGE_SEND_FAILED)`. Pesan masuk yang gagal didekripsi dibuang (tidak ditampilkan sebagai teks acak) |
| Log | Lihat [8.6](#86-logging). Kunci enkripsi dan isi pesan tidak pernah ditulis ke log |
| Komponen pihak ketiga | Daftar dan lisensi di `assets/dolphin-livechat/` dalam AAR (`THIRD_PARTY_NOTICES.txt`, `sbom.cdx.json`) |

**Batasan yang butuh perubahan backend** (tidak bisa diselesaikan dari SDK saja):

- `clientSecret` berada di aplikasi, dan token OAuth didapat dengan password grant memakai `clientId`/`clientSecret`, sehingga token terikat ke **client**, bukan ke user. Secret di aplikasi mobile bisa diekstrak. Idealnya backend bank menerbitkan token per user yang berumur pendek.
- `sessionToken` (penentu topic STOMP) adalah `md5(username + email + phoneNumber + uid)`, jadi bisa ditebak dari data user. Keamanannya bergantung pada broker yang memeriksa hak subscribe per user.
- Enkripsi pesan memakai AES-CBC tanpa MAC, dengan kunci turunan dari `clientSecret`. Pada praktiknya, kerahasiaan pesan bergantung pada TLS.
- `token` dan `access_token` dikirim di query string REST dan di path URL WebSocket, sehingga bisa tercatat di log proxy/server.

### 8.11 Satu giliran per percakapan

SDK **tidak** memblokir pengiriman pesan saat bot masih menjawab. Kalau app mengizinkan, user bisa mengirim pesan baru (lewat ketikan, pill, card, atau lampiran) sebelum jawaban sebelumnya selesai, dan dua jawaban akan berjalan bersamaan.

Pola yang dipakai sample app:

- Anggap "sedang menjawab" sejak bubble pesan user muncul sampai balasan bot pertama datang, atau sampai jawaban AI selesai (`GeneratingStatusEvent.isGenerated`, `Chat.State.GENERATED`, atau `GenerationStoppedEvent`).
- Selama itu, tolak semua jalur kirim dan redupkan komponen yang bisa diklik.
- Tambahkan guard klik ganda per komponen: listener di view bisa memegang data lama sampai list ter-render ulang.

Sample app juga memakai variasi untuk card (`radio`): klik hanya mengisi input dengan `payload`, dan pengiriman tetap lewat tombol Send. Ini pilihan UI, bukan perilaku SDK.

## 9. Pemetaan endpoint

Semua REST memakai `channelUrl` sebagai base URL. Berguna untuk debugging dan koordinasi dengan backend.

| Fungsi SDK | Endpoint |
|---|---|
| `connect()` (token) | `POST /oauth/token` (Basic auth; password grant lalu refresh grant) |
| `connect()` (`multiSession = true`) | `GET /uid` |
| Koneksi realtime | `wss://<host>/webchat/websocket?access_token=<token>`, STOMP heartbeat 25s |
| `sendMessage`, `sendReaction`, trigger menu | STOMP `SEND /app/wmessage` |
| Pesan masuk | STOMP `SUBSCRIBE /topic/message-<sessionToken>` |
| Ack pesan keluar | STOMP `SUBSCRIBE /topic/ack-<accessToken>` |
| `sendFile` | `POST /webchat/upload` (multipart), lalu STOMP |
| Antrian (`enableChatQueue`) | `POST /webchat/queue` |
| `getHistoryList`, restore | `POST /webchat/panel/history` |
| `getTicketHistory`, restore | `POST /webchat/tickethistory` |
| `deleteHistoryItem` | `POST /webchat/panel/history/delete` |
| `startNewChat` | `POST /webchat/clear/contact`, lalu `POST /webchat/close` |
| Rating: cari contact | `GET /webchat/contact/idWithSocialId` |
| Rating: ambil ID | `GET /webchat/generative/id` |
| `sendGenerativeRating`, `toggleFavoriteChat` | `POST /webchat/generative/rating` |
| Status generate | `GET /webchat/generating/status` (butuh header `Content-Type: application/json`) |
| `cancelStreaming` | `POST /ticketNumber`, lalu `POST /webchat/generating/cancel` |

---

## 10. Error dan troubleshooting

| Gejala | Penyebab umum | Tindakan |
|---|---|---|
| Handler `@Subscribe` tidak pernah dipanggil | Import EventBus salah: memakai `org.greenrobot.eventbus` dengan AAR tunggal (bus yang berbeda) | Import `com.imi.dolphin.livechat.eventbus.*` |
| Handler jalan di debug, tidak di release | AAR lama tanpa rule R8 untuk EventBus yang digeser; R8 membuang method `@Subscribe` | Pakai AAR tunggal terbaru |
| Crash `Unable to create call adapter … Single return type must be parameterized` di release | AAR lama: R8 full mode membuang generic signature `Single<…>` | Pakai AAR terbaru (rule sudah ditambahkan, juga di AAR biasa) |
| `IllegalArgumentException: channelUrl harus memakai https://` | `channelUrl` memakai `http://` | Pakai `https://`; untuk development lokal set `allowInsecureHttp = true` |
| `SSLPeerUnverifiedException: Certificate pinning failure` | `certificatePins` tidak cocok dengan sertifikat server (mis. sertifikat diganti, atau ada proxy yang memotong TLS) | Perbarui pin; pastikan ada pin cadangan |
| `NoClassDefFoundError` saat runtime | Hanya pada AAR **biasa**: dependency wajib belum ditambahkan | Pakai AAR tunggal, atau lengkapi daftar di README 1.d |
| `ConnectEvent(FAILED)` dengan `message` berakhiran "gagal setelah 3 kali percobaan ulang" | Jaringan/server tidak bisa dijangkau | Cek jaringan; `connect()` lagi |
| `message = "STOMP connection error : null"` | Library STOMP tidak memberi alasan saat soket putus | Normal untuk putus jaringan |
| `HTTP 401` pada request pertama contact baru | Sesi belum terbentuk di server | SDK otomatis mengulang (maks 3x) |
| `GenerativeRatingEvent(FAILED, "chat_id kosong")` | ID tidak tertangkap selama generate, atau balasan bukan LLM | Tidak perlu ditangani untuk dialog/FAQ. Untuk LLM, cek `adb logcat` |
| `NewChatEvent(SUCCESS)` tapi chat lama muncul lagi | Server tidak menutup tiket (mis. `clear/contact` balas `Resource not found`, `close` menutup tiket lain). Terjadi pada contact dengan data tidak konsisten di server | Cek respons `clear/contact` dan `close` di log, lalu eskalasi ke backend |
| Pesan bot dari riwayat saling menimpa di UI | UI memakai `Chat.id` sebagai kunci tetapi ada `id` kosong | SDK sudah fallback ke `ticket.id`. Pastikan SDK versi terbaru |
| JSON `{"components":...}` tampil mentah di bubble | App memakai AAR lama (tanpa `ChatComponent`), atau JSON-nya tidak valid | Pakai SDK terbaru. Cek format di README; JSON invalid sengaja dibiarkan di teks |
| Komponen tampil tapi kepotong di bubble | Container komponen `match_parent` di dalam bubble `wrap_content` (lebar tidak ikut dihitung) | Set container `wrap_content` dan beri lebar/min-width pada child |
| Baris baru dari bot nyatu jadi satu paragraf | Markdown menganggap newline tunggal sebagai spasi | Pasang `SoftBreakAddsNewLinePlugin` (Markwon), atau backend memberi dua spasi di akhir baris |
| Tidak ada log HTTP di Logcat | Logging mati (default) atau tag salah | Set `enableNetworkLogging = true` (debug saja), tag `okhttp.OkHttpClient` |
| Tidak ada log SDK sama sekali | `enableDebugLog` mati (default) | Set `enableDebugLog = true` di build debug |

Melihat log (build debug dengan `enableNetworkLogging` dan `enableDebugLog` aktif):

```bash
adb logcat -c && adb logcat -s okhttp.OkHttpClient DolphinSDK StompConnector
```

(`DolphinSDK` adalah tag yang dipakai sample app untuk log event, hanya di build debug. Tag internal SDK berbeda per kelas, dan di release ter-obfuscate.)

---

## 11. Batasan yang diketahui

- Pesan yang gagal terkirim tidak di-retry otomatis dan `errorMessage`-nya `null` untuk kegagalan STOMP.
- `ChatHistoryEvent` dipakai bersama oleh restore otomatis dan `getTicketHistory`; app harus membedakannya.
- `QueueEvent` hanya dikirim sekali saat connect.
- `getHistoryList` tidak punya paging; hanya `count`.
- `NewChatEvent(SUCCESS)` tidak menjamin tiket tertutup di server (kegagalan `clear/contact` dianggap non-fatal).
- Jalur cancel dengan `stoppedMessage` (stop di tengah streaming) belum diuji langsung terhadap server.
- Model `FavoriteChat` ada tetapi belum dipakai: daftar favorite belum punya endpoint.
- Komponen: memilih opsi lewat `sendReaction` selalu menampilkan bubble user (title). Belum ada API kirim payload tanpa bubble.
- Komponen: pesan user berisi payload tersimpan di server dan tampil mentah di riwayat; status "sudah dipilih" tidak dipulihkan dari riwayat.
- Komponen: type `radio` / `confirmation` / `menu` saja. Type lain jadi `Unknown`.
- `sendConfirmation` belum melakukan apa-apa karena endpoint konfirmasi belum ada. Status "sudah dipilih" hanya di UI (lokal).
- `ConnectFailureReason` memakai heuristik exception; `NO_INTERNET` vs `SERVER_UNREACHABLE` bisa ambigu. Kasus `SERVER_UNREACHABLE` dan `SERVER_ERROR` baru dicakup unit test, belum diuji langsung terhadap server mati.
- SDK tidak memblokir pengiriman saat bot masih menjawab; aturan satu giliran tugas app (lihat [8.11](#811-satu-giliran-per-percakapan)).
- `Chat.icon` (ikon pill yang di-tap) tidak dikirim ke server dan tidak dipulihkan dari riwayat.
- Batasan keamanan yang butuh perubahan backend: lihat [8.10](#810-keamanan).
- Field payload `language` dikirim backend dalam bentuk terenkripsi, tetapi SDK tidak mendekripsinya (belum dipakai). Field `summary`, `displayMessage`, `documentId` dari backend belum diteruskan ke app.
- AAR tunggal: belum diuji di app yang memakai rule R8 sendiri yang agresif, atau Kotlin stdlib di bawah 1.9.
- Perilaku di atas diverifikasi terhadap environment Apollo; environment lain bisa berbeda (mis. endpoint rating di beta mengembalikan `result: null`).
