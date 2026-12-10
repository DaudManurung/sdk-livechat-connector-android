# Dolphin LiveChat: Sample Response SDK

 
## Daftar isi

1. [ConnectEvent](#1-connectevent)
2. [ConnectRetryEvent](#2-connectretryevent)
3. [ChatEvent](#3-chatevent)
4. [ChatHistoryEvent](#4-chathistoryevent)
5. [HistoryListEvent](#5-historylistevent)
6. [HistoryDeleteEvent](#6-historydeleteevent)
7. [NewChatEvent](#7-newchatevent)
8. [HandoverEvent](#8-handoverevent)
9. [QueueEvent](#9-queueevent)
10. [GeneratingStatusEvent](#10-generatingstatusevent)
11. [GenerativeRatingEvent](#11-generativeratingevent)
12. [GenerationStoppedEvent](#12-generationstoppedevent)
13. [RatingSubmittedEvent](#13-ratingsubmittedevent)
14. [FavoriteToggleEvent](#14-favoritetoggleevent)
15. [FileValidationEvent](#15-filevalidationevent)

---

## 1. ConnectEvent

Dikirim oleh `connect()` dan setiap perubahan koneksi. `status` = `SUCCESS` / `FAILED` / `CLOSE`.

```kotlin
ConnectEvent(status = ConnectEvent.Status.SUCCESS)

ConnectEvent(
    status = ConnectEvent.Status.FAILED,
    message = "failed to connect to beta.example.com/203.0.113.10:31512",
    failureReason = ConnectFailureReason.SERVER_UNREACHABLE,
    httpCode = null,
)

ConnectEvent(
    status = ConnectEvent.Status.FAILED,
    message = "Expected HTTP 101 response but was '503 Service Unavailable'",
    failureReason = ConnectFailureReason.SERVER_ERROR,
    httpCode = 503,
)

ConnectEvent(status = ConnectEvent.Status.CLOSE)
```

`failureReason` hanya terisi untuk `FAILED`: `NO_INTERNET`, `SERVER_UNREACHABLE`, `SERVER_ERROR`, `UNAUTHORIZED`, `UNKNOWN`.

```kotlin
@Subscribe(threadMode = ThreadMode.MAIN)
fun onConnectEvent(e: ConnectEvent) = when (e.status) {
    ConnectEvent.Status.SUCCESS -> showChat()
    ConnectEvent.Status.FAILED -> showError(
        when (e.failureReason) {
            ConnectFailureReason.NO_INTERNET -> "Tidak ada koneksi internet."
            ConnectFailureReason.SERVER_UNREACHABLE -> "Layanan tidak dapat dijangkau."
            ConnectFailureReason.SERVER_ERROR -> "Sistem sedang dalam pemeliharaan."
            ConnectFailureReason.UNAUTHORIZED -> "Sesi tidak valid."
            ConnectFailureReason.UNKNOWN, null -> "Gagal terhubung."
        }
    )
    ConnectEvent.Status.CLOSE -> showSplash()
}
```

## 2. ConnectRetryEvent

Dikirim **sebelum** tiap percobaan sambung ulang. Selama retry berjalan, `ConnectEvent` `FAILED`/`CLOSE` ditahan; kalau semua percobaan habis, baru `FAILED` lalu `CLOSE`.

```kotlin
ConnectRetryEvent(
    attempt = 1, maxAttempts = 3, delayMs = 2000,
    afterConnected = false,
    reason = "timeout",
    failureReason = ConnectFailureReason.SERVER_UNREACHABLE,
    httpCode = null,
)

ConnectRetryEvent(
    attempt = 2, maxAttempts = 3, delayMs = 4000,
    afterConnected = true,
    reason = "Expected HTTP 101 response but was '502 Bad Gateway'",
    failureReason = ConnectFailureReason.SERVER_ERROR,
    httpCode = 502,
)
```

Saran UI: tampilkan "Menyambung ulang (attempt/maxAttempts)" dan kalau `afterConnected = true`, nonaktifkan input chat selama retry.

## 3. ChatEvent

Event paling sering. Cek `status` dulu, lalu `type`.

| `status` | Arti |
|---|---|
| `INCOMING` | Ada `chat` baru. `type = INCOMING` dari bot/agent, `OUTGOING` pesan kita sendiri |
| `MESSAGE_SENT` / `MESSAGE_READ` | Status pesan kita sendiri (`chatId` = id pesan) |
| `MESSAGE_SEND_FAILED` | Pesan gagal terkirim |
| `AGENT_TYPING` | Agent sedang mengetik |

### 3.1 Pesan kita sendiri

```kotlin
ChatEvent(
    chatId = "",
    chat = Chat(
        id = "1796197680123", answer = false, text = "Cek saldo",
        type = Chat.Type.TEXT, state = Chat.State.SENDING,
        createdAt = Date(1796197680123),
    ),
    status = ChatEvent.Status.INCOMING,
    type = ChatEvent.Type.OUTGOING,
)

ChatEvent(chatId = "1796197680123", status = ChatEvent.Status.MESSAGE_SENT, type = ChatEvent.Type.OUTGOING)

ChatEvent(chatId = "1796197680123", status = ChatEvent.Status.MESSAGE_READ, type = ChatEvent.Type.OUTGOING)

ChatEvent(chatId = "1796197680123", status = ChatEvent.Status.MESSAGE_SEND_FAILED,
          type = ChatEvent.Type.OUTGOING, errorMessage = null)

ChatEvent(chatId = "1796197680124", status = ChatEvent.Status.MESSAGE_SEND_FAILED,
          type = ChatEvent.Type.OUTGOING, errorMessage = "Upload gagal")
```

### 3.2 Balasan bot: teks biasa (dialog / FAQ)

`state = null` artinya bukan jawaban AI streaming, **tidak bisa di-rating**.

```kotlin
ChatEvent(
    chat = Chat(
        id = "1796197681000", answer = true,
        text = "Halo, saya DIVA. Ada yang bisa dibantu?",
        type = Chat.Type.TEXT, state = null,
        createdAt = Date(1796197681000),
        dolphinAgent = DolphinAgent(userId = "bot", name = "bot", avatar = "", isHumanAgent = false),
    ),
    status = ChatEvent.Status.INCOMING,
    type = ChatEvent.Type.INCOMING,
)
```

### 3.3 Balasan bot: jawaban AI (streaming)

`Chat.id` **sama** di setiap chunk. Teks `STREAMING` bersifat **kumulatif** (tiap chunk berisi seluruh teks sejauh ini), jadi timpa, jangan append.

```kotlin
Chat(id = "1796197682000", answer = true, text = "Generative AI sedang dalam proses..",
     type = Chat.Type.TEXT, state = Chat.State.STREAMING_FIRST)

Chat(id = "1796197682000", answer = true, text = "Saldo Anda saat ini",
     type = Chat.Type.TEXT, state = Chat.State.STREAMING)
Chat(id = "1796197682000", answer = true, text = "Saldo Anda saat ini Rp1.250.000.",
     type = Chat.Type.TEXT, state = Chat.State.STREAMING)

Chat(
    id = "1796197682000", answer = true,
    text = "Saldo Anda saat ini Rp1.250.000.",
    type = Chat.Type.TEXT, state = Chat.State.GENERATED,
    sourceDocuments = listOf(
        ChatSourceDocument(
            id = "doc-1", title = "Panduan Rekening", filePath = "panduan-rekening.pdf",
            downloadable = true, url = "https://example.com/files/panduan-rekening.pdf",
        )
    ),
)
```

Semuanya dibungkus `ChatEvent(chat = <Chat di atas>, status = INCOMING, type = INCOMING)`.

### 3.4 Balasan bot: quick reply

```kotlin
Chat(
    id = "1796197683000", answer = true, text = "Pilih topik:",
    type = Chat.Type.QUICK_REPLY,
    quickReplyList = listOf(
        QuickReply(label = "Cek saldo", value = "cek saldo"),
        QuickReply(label = "Mutasi", value = "mutasi"),
    ),
)

QuickReply(label = "👍", value = "{like-survey:abc}", reactionType = QuickReplyReactionType.LIKE)
QuickReply(label = "👎", value = "{dislike-survey:abc}", reactionType = QuickReplyReactionType.DISLIKE)
```

Klik: kalau `reactionType` `LIKE`/`DISLIKE`, panggil `sendReaction(quickReply)`; selain itu `sendMessage(quickReply.value)`.

### 3.5 Balasan bot: button carousel

```kotlin
Chat(
    id = "1796197684000", answer = true, type = Chat.Type.BUTTON_CAROUSEL,
    buttonCarouselList = listOf(
        ButtonCarousel(
            id = "c1", pictureLink = "https://example.com/img/promo.png",
            title = "Cashback QRIS", subTitle = "Hingga 20%",
            buttonValues = JSONArray("""["Lihat detail"]"""),
            buttonActions = listOf(
                ButtonAction(name = "Lihat detail", value = "detail promo", type = ButtonActionType.QUICK_REPLY),
                ButtonAction(name = "Buka web", value = "https://example.com/promo", type = ButtonActionType.DEEPLINK),
            ),
            isShown = true,
        )
    ),
)
```

`ButtonActionType` dari `value`: tag HTML → `HTML`; bukan URL → `QUICK_REPLY` (kirim `value` sebagai pesan); `form.client` → `FORM`; `payment.client` → `PAYMENT`; `think.3dolphins.ai` → `THINK`; `view=widget` → `WIDGET`; URL lain → `DEEPLINK`.

### 3.6 Balasan bot: komponen interaktif

Blok `{"components":[...]}` sudah dipisah dari `text`. Format JSON lengkap ada di README bagian *Komponen interaktif*.

```kotlin
Chat(
    id = "1796197685000", answer = true,
    text = "Silakan pilih kartu:",                // sudah bersih dari JSON
    type = Chat.Type.TEXT,
    components = listOf(
        ChatComponent.Radio(
            position = "vertical", selected = null,
            options = listOf(
                ChatComponent.Option("Visa Platinum", "•••• 1234", "Rp4.500.000,00", "card:1234"),
                ChatComponent.Option("Master", null, null, "card:5678"),
            ),
        ),
        ChatComponent.Confirmation(
            selected = null,
            data = listOf(
                ChatComponent.ConfirmationItem("Tolak", ConfirmationAction.REJECT),
                ChatComponent.ConfirmationItem("Terima", ConfirmationAction.ACCEPT),
            ),
        ),
        ChatComponent.Menu(
            items = listOf(ChatComponent.MenuItem("Cek Saldo", "cek saldo", icon = "https://example.com/i/saldo.png"))
        ),
        ChatComponent.Unknown(type = "slider", raw = """{"type":"slider","min":0,"max":10}"""),
    ),
)
```

Aksi user: `Radio`/`Menu` → `sendReaction(item.toQuickReply())`; `Confirmation` → `sendConfirmation(item.action)` (bukan pesan chat).

#### Contoh kasus: pilih kartu kredit (radio)

Balasan bot berisi teks pengantar dan tiga kartu. Teks di `chat.text` sudah bersih dari JSON; kartu digambar dari `chat.components`.

```kotlin
ChatEvent(
    chatId = null,
    chat = Chat(
        id = "1796197685000",
        answer = true,
        text = "Tentu. DIVA lihat anda memiliki beberapa kartu kredit. Silahkan pilih kartu dan transaksi yang ingin dicek:",
        type = Chat.Type.TEXT,
        state = null,
        createdAt = Date(/* 09:30 */),
        dolphinAgent = DolphinAgent(userId = "bot", name = "bot", avatar = "", isHumanAgent = false),
        components = listOf(
            ChatComponent.Radio(
                position = "vertical",
                selected = null,
                options = listOf(
                    ChatComponent.Option(
                        title = "Kartu Kredit Visa Platinum",
                        subtitle = "•••• 1234",
                        description = "Rp4.500.000,00 - Tokopedia",
                        payload = "Kartu Kredit Visa Platinum",
                    ),
                    ChatComponent.Option(
                        title = "Kartu Kredit Master Gold",
                        subtitle = "•••• 5678",
                        description = "Rp3.500.000,00 - Zalora",
                        payload = "Kartu Kredit Master Gold",
                    ),
                    ChatComponent.Option(
                        title = "Kartu Kredit JCB Ultimate",
                        subtitle = "•••• 8012",
                        description = "Rp1.500.000,00 - Lazada",
                        payload = "Kartu Kredit JCB Ultimate",
                    ),
                ),
            )
        ),
    ),
    status = ChatEvent.Status.INCOMING,
    type = ChatEvent.Type.INCOMING,
    errorMessage = null,
)
```

Pesan user yang mendahuluinya (teks biasa, tiga event berurutan):

```kotlin
// 1) Bubble lokal, dikirim sinkron saat sendMessage() dipanggil
ChatEvent(
    chatId = "",
    chat = Chat(
        id = "1796197680123",
        answer = false,
        text = "Halo, saya mau cek transaksi yang bisa diubah jadi cicilan.",
        type = Chat.Type.TEXT,
        state = Chat.State.SENDING,
        createdAt = Date(/* 09:30 */),
    ),
    status = ChatEvent.Status.INCOMING,
    type = ChatEvent.Type.OUTGOING,
    errorMessage = null,
)

// 2) Server menerima (bisa datang lebih dari sekali, buat idempotent)
ChatEvent(chatId = "1796197680123", chat = null, status = ChatEvent.Status.MESSAGE_SENT, type = ChatEvent.Type.OUTGOING)

// 3) Dibaca (kalau server mengirim)
ChatEvent(chatId = "1796197680123", chat = null, status = ChatEvent.Status.MESSAGE_READ, type = ChatEvent.Type.OUTGOING)
```

Catatan:

- `chatId = null` pada balasan bot itu wajar: id pesan ada di `chat.id`. `chatId` baru terisi di `MESSAGE_SENT` / `MESSAGE_READ`, dan sama dengan `chat.id` bubble yang mau di-update.
- Pada pesan user, `chatId` event pertama sengaja `""` karena bubble lokal dibuat sebelum server memberi id.
- Saat user memilih kartu, panggil `sendReaction(option.toQuickReply())`. Bubble user menampilkan `title`, sedangkan yang dikirim ke bot adalah `payload`, yang tidak terlihat di UI. Nilai `payload` ditentukan dialog di backend; pada contoh ini (capture asli dari HP) isinya sama dengan `title`, tapi bisa berupa kode lain seperti `menu:jadwal_bifast` pada komponen menu.
- `state = null` mengasumsikan balasan dialog/FAQ (bukan jawaban AI streaming), jadi tidak bisa di-rating. Kalau balasan berasal dari LLM, `state` jadi `GENERATED`.
- `id` dan `createdAt` hanya ilustrasi; nilai sebenarnya dari server.

#### Contoh kasus: tap pill menu (bubble user dengan ikon)

Saat user tap pill `menu`, app memanggil `sendReaction(item.toQuickReply())`. Bubble user menampilkan `title` pill, dan **ikon pill ikut dibawa lewat `Chat.icon`**. Yang dikirim ke bot adalah `payload`, bukan teks bubble.

```kotlin
// Pill yang di-tap
ChatComponent.MenuItem(
    title = "Bagaimana cara klaim cashback Rp25.000,00 setiap pembayaran menggunakan QRIS",
    payload = "menu:cashback_qris",
    icon = "https://example.com/i/shopping_bags_3d.png",
)

// 1) Bubble lokal, dikirim sinkron saat sendReaction() dipanggil
ChatEvent(
    chatId = "",
    chat = Chat(
        id = "1796703400123",
        answer = false,
        text = "Bagaimana cara klaim cashback Rp25.000,00 setiap pembayaran menggunakan QRIS",  // = title
        type = Chat.Type.TEXT,
        state = Chat.State.SENDING,
        createdAt = Date(),
        dolphinAgent = null,
        components = null,
        icon = "https://example.com/i/shopping_bags_3d.png",                                 // = MenuItem.icon
    ),
    status = ChatEvent.Status.INCOMING,
    type = ChatEvent.Type.OUTGOING,
    errorMessage = null,
)

// 2) Server menerima
ChatEvent(chatId = "1796703400123", chat = null, status = ChatEvent.Status.MESSAGE_SENT, type = ChatEvent.Type.OUTGOING)
```

Catatan:

- `icon` hanya terisi pada bubble keluar dari `sendReaction` dengan `QuickReply.icon` terisi. Pesan yang diketik user, pesan masuk, dan `Option` (radio) selalu `null`.
- `icon` **tidak dikirim ke server** dan **tidak dipulihkan dari riwayat**. Setelah chat di-restore, bubble itu tampil tanpa ikon.
- `title` pill yang tampil di bubble adalah apa yang dikirim backend di komponen `menu`. Kalau desain ingin kalimat yang lebih panjang daripada `title` pill, backend yang mengubah `title`-nya.

### 3.7 Balasan bot: media

```kotlin
Chat(id = "1796197686000", answer = true, type = Chat.Type.IMAGE,
     mediaLink = "https://beta.example.com/media/abc.png?access_token=...")   // URL sudah memuat access_token
```

### 3.8 Balasan agent manusia

```kotlin
Chat(
    id = "1796197687000", answer = true, text = "Halo, saya Rina dari tim support.",
    type = Chat.Type.TEXT,
    dolphinAgent = DolphinAgent(userId = "agent-42", name = "Rina", avatar = "https://example.com/a/rina.png", isHumanAgent = true),
)

ChatEvent(chatId = "agent-42", status = ChatEvent.Status.AGENT_TYPING, type = ChatEvent.Type.INCOMING)
```

## 4. ChatHistoryEvent

Dikirim saat restore chat setelah connect dan saat `getTicketHistory(ticketNumber)`. `chatList` sudah terurut dari lama ke baru dan **elemennya nullable** (`List<Chat?>`). Semua `state = SENT`.

```kotlin
ChatHistoryEvent(
    status = Status.SUCCESS,
    chatList = listOf(
        Chat(id = "1796197680123", answer = false, text = "Cek saldo", type = Chat.Type.TEXT,
             state = Chat.State.SENT, createdAt = Date(1796197680123)),
        Chat(id = "1796197682000", answer = true, text = "Saldo Anda saat ini Rp1.250.000.", type = Chat.Type.TEXT,
             state = Chat.State.SENT, createdAt = Date(1796197682000),
             dolphinAgent = DolphinAgent(userId = "bot", name = "bot", avatar = "", isHumanAgent = false)),
    ),
)

ChatHistoryEvent(status = Status.FAILED, message = "HTTP 500 Internal Server Error")
```

Catatan: `Chat.id` dari riwayat = transactionId, atau id tiket kalau transactionId kosong (balasan dialog). Status "sudah dipilih" pada komponen **tidak** dipulihkan, kecuali backend mengirim `selected`.

## 5. HistoryListEvent

Hasil `getHistoryList(count)`. Hanya ringkasan tiket, **tanpa isi pesan**.

```kotlin
HistoryListEvent(
    status = Status.SUCCESS,
    items = listOf(
        HistoryItem(ticketNumber = "TCK-0002", firstMessageDate = 1796197680000,
                    ticketStatus = "Open", topicMessage = "Cek saldo", agentAssigned = false),
        HistoryItem(ticketNumber = "TCK-0001", firstMessageDate = 1795765560000,
                    ticketStatus = "Closed", topicMessage = "halo", agentAssigned = true),
    ),
    hasMore = true,
)

HistoryListEvent(status = Status.FAILED, message = "Unable to resolve host \"beta.example.com\"")
```

`firstMessageDate` = epoch milidetik. `hasMore = true` → untuk "lihat lebih banyak", panggil lagi `getHistoryList` dengan `count` lebih besar (endpoint tanpa paging). `topicMessage` adalah pesan pertama tiket dari backend, jadi bisa berisi trigger menu.

## 6. HistoryDeleteEvent

```kotlin
HistoryDeleteEvent(status = Status.SUCCESS, ticketNumber = "TCK-0001")
HistoryDeleteEvent(status = Status.FAILED, ticketNumber = "TCK-0001", message = "HTTP 404")
```

## 7. NewChatEvent

Hasil `startNewChat()`.

```kotlin
NewChatEvent(status = Status.SUCCESS)
NewChatEvent(status = Status.FAILED, message = "Resource not found")
```

## 8. HandoverEvent

Chat pindah bot ↔ agent manusia. Dikirim **sekali** saat transisi. Kalau UI baru dibuka setelahnya, cek `chatConnector.isHandedOverToAgent()`.

```kotlin
HandoverEvent(toHumanAgent = true, agentName = "Rina", agentAvatar = "https://example.com/a/rina.png", transactionId = "1796197687000")

HandoverEvent(toHumanAgent = false)
```

## 9. QueueEvent

Hanya kalau `enableChatQueue = true`. `queue` = posisi antrian.

```kotlin
QueueEvent(queue = 3)
```

## 10. GeneratingStatusEvent

Hasil polling status jawaban AI. Dikirim **setiap nilai `state` berubah**. `transactionId` = `Chat.id` jawaban yang sedang di-generate.

```kotlin
GeneratingStatusEvent(transactionId = "1796197682000", state = "QUEUEING")
GeneratingStatusEvent(transactionId = "1796197682000", state = "GENERATING")
GeneratingStatusEvent(transactionId = "1796197682000", state = "GENERATED")   // isGenerated == true
```

`state` bertipe String; bandingkan tanpa peduli huruf besar/kecil, atau pakai `isGenerated`.

## 11. GenerativeRatingEvent

Dikirim setelah jawaban AI selesai. Memberi `generativeChatId` yang dibutuhkan untuk rating/favorit. Tidak dikirim untuk jawaban yang dihentikan, dialog, atau FAQ.

```kotlin
GenerativeRatingEvent(status = Status.SUCCESS, transactionId = "1796197682000", generativeChatId = "gen-7f3a")

GenerativeRatingEvent(status = Status.FAILED, transactionId = "1796197682000", message = "chat_id kosong")
```

Pasangkan `generativeChatId` ke bubble dengan `transactionId` (= `Chat.id`). Tombol rating/favorit baru aktif setelah event ini `SUCCESS`.

## 12. GenerationStoppedEvent

Jawaban AI dihentikan lewat `cancelStreaming(transactionId)` atau server melaporkan `CANCELLED`.

```kotlin
GenerationStoppedEvent(transactionId = "1796197682000", stoppedMessage = "Saldo Anda saat ini")

GenerationStoppedEvent(transactionId = "1796197682000", stoppedMessage = null)
```

Teks "Response not generated." / "Stopped generating" **dirender oleh app**, server tidak mengirimnya.

## 13. RatingSubmittedEvent

Hasil `sendGenerativeRating(...)`. `rating` = `GenerativeRatingType`: `NONE`, `UP`, `DOWN`.

```kotlin
RatingSubmittedEvent(status = Status.SUCCESS, generativeChatId = "gen-7f3a", rating = GenerativeRatingType.UP)
RatingSubmittedEvent(status = Status.FAILED, generativeChatId = "gen-7f3a", rating = GenerativeRatingType.DOWN, message = "HTTP 500")
```

## 14. FavoriteToggleEvent

Hasil `toggleFavoriteChat(...)`. `isFavorite` = status **setelah** toggle.

```kotlin
FavoriteToggleEvent(status = Status.SUCCESS, generativeChatId = "gen-7f3a", isFavorite = true)
FavoriteToggleEvent(status = Status.FAILED, generativeChatId = "gen-7f3a", isFavorite = false, message = "HTTP 500")
```

## 15. FileValidationEvent

`sendFile()` menolak file. **Dikirim bersamaan** dengan `ChatEvent(MESSAGE_SEND_FAILED)`.

```kotlin
FileValidationEvent(reason = FileValidationResult.Reason.EXTENSION_NOT_ACCEPTED,
                    message = "Format file tidak didukung", fileName = "malware.exe")
FileValidationEvent(reason = FileValidationResult.Reason.EXCEEDS_MAX_SIZE,
                    message = "Ukuran file melebihi batas maksimum 5 MB.", fileName = "video.mp4")
FileValidationEvent(reason = FileValidationResult.Reason.RESTRICTED_CHARACTER,
                    message = "Nama file mengandung karakter tidak diizinkan", fileName = "laporan;final.pdf")
FileValidationEvent(reason = FileValidationResult.Reason.FILE_NOT_READABLE,
                    message = "File tidak dapat dibaca", fileName = "hilang.pdf")
```

`message` untuk `EXCEEDS_MAX_SIZE` memakai `maxUploadMessage` dari `DolphinCore` (default: "Ukuran file melebihi batas maksimum [max_filesize]."). Teks pada reason lain di atas hanya ilustrasi.
