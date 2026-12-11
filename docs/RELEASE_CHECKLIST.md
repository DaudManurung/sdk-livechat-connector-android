# Checklist Rilis AAR Tunggal

Dipakai setiap kali AAR tunggal akan dikirim ke client (mis. tim D-Bank PRO), termasuk rilis perbaikan CVE.
Semua library pihak ketiga ada di dalam AAR, jadi **pengujian dan remediasinya tanggung jawab tim SDK**, bukan tim app.

---

## 1. Prasyarat (sekali per mesin)

| Kebutuhan | Keterangan |
|---|---|
| JDK 17+ | `tools/regression.sh` memilih JDK 17+ otomatis di macOS kalau `JAVA_HOME` terlalu lama |
| Android SDK | Path diambil dari `ANDROID_HOME` / `ANDROID_SDK_ROOT` / `~/Library/Android/sdk` |
| Python 3 | Untuk verifikasi AAR dan scan CVE (hanya library bawaan Python) |
| `adb` + HP Android (opsional) | Untuk uji di device. Tanpa device, langkah itu di-*skip* |
| Akses internet | Scan CVE memanggil osv.dev dan Maven Central (hanya nama + versi library yang dikirim) |

Credential untuk uji di device: buat `tools/depcheck/local.properties` (**di-ignore git, jangan di-commit**):

```properties
dolphin.clientId=<CLIENT_ID environment uji>
dolphin.clientSecret=<CLIENT_SECRET environment uji>
dolphin.channelUrl=https://<host environment uji>
# opsional:
dolphin.username=sdk-regression          # identitas uji terpisah, jangan pakai akun tester
dolphin.email=sdk-regression@example.com
dolphin.phone=080000000000
dolphin.testMessage=halo                 # pesan yang dikirim app uji
dolphin.expectGenerative=false           # true: tunggu jawaban AI selesai + rating (pesan harus memicu LLM)
```

Nilai yang sama bisa diberikan lewat environment variable (`DOLPHIN_CLIENTID`, `DOLPHIN_CLIENTSECRET`, `DOLPHIN_CHANNELURL`, ...), misalnya di CI.

---

## 2. Regression otomatis

```bash
tools/regression.sh                 # semua langkah
tools/regression.sh --skip-device   # tanpa HP (mis. di CI)
tools/regression.sh --skip-cve      # tanpa scan CVE (mis. offline)
```

| # | Langkah | Lolos kalau |
|---|---|---|
| 1 | Unit test SDK | Semua test hijau |
| 2 | `./gradlew singleAar` | AAR tunggal terbentuk; library yang di-embed semuanya tercatat di `legal/sbom.cdx.json` |
| 3 | `tools/verify_single_aar.py` | Semua class di bawah `com/imi/dolphin/livechat/`; tidak ada rujukan runtime ke package library asli; rujukan keluar hanya ke platform/Kotlin/opsional; rule R8 penting ada; notices lengkap |
| 4 | `tools/cve_scan.py` | 0 kerentanan diketahui. Hasil tersimpan di `docs/CVE_SCAN.md` |
| 5 | Build `tools/depcheck` (release, R8, rule app kosong) | Classpath app uji **hanya** `kotlin-stdlib` |
| 6 | Jalankan app uji di HP | Classloader app tidak melihat satu pun library asli; connect sukses; pesan terkirim; balasan bot diterima (`DEPCHECK RESULT: PASS`) |

Hasil akhir dicetak sebagai ringkasan; exit code bukan 0 kalau ada langkah yang gagal.

---

## 3. Uji manual di sample app (build release)

Pasang AAR baru di `sample-mobile-app/app/libs/` (hapus yang lama), build **release** (R8), lalu:

- [ ] Connect berhasil; menu pill muncul dengan ikon
- [ ] Tap pill: bubble user berikon, jawaban AI streaming sampai selesai, tombol 👍/👎 muncul dan rating terkirim
- [ ] Selama bot menjawab: kirim teks / tap pill / tap card / lampiran ditolak ("Sedang menjawab"), komponen redup
- [ ] Kirim `card`: daftar kartu muncul; tap card mengisi input, Send mengirim payload, card terkunci
- [ ] Terima/Tolak (komponen confirmation) terkunci setelah dipilih
- [ ] Link di balasan bot bisa dibuka (markdown `[teks](url)` dan URL polos)
- [ ] Buka riwayat, muat percakapan lama
- [ ] Mode pesawat sebentar saat terkoneksi: reconnect otomatis (maks. 3x), lalu kembali normal
- [ ] Logcat build release **tidak** memuat isi chat, token, email, atau nomor telepon (`adb logcat --pid=<pid>`)

---

## 4. Update atau patch library (termasuk karena CVE)

1. Ubah versi di `gradle/libs.versions.toml` / `build.gradle.kts`.
2. Perbarui `legal/sbom.cdx.json` dan `legal/THIRD_PARTY_NOTICES.txt` (versi, dan lisensi kalau berubah). Task `singleAar` sengaja gagal kalau ada library yang belum tercatat.
3. Kalau package library baru belum digeser, tambahkan `relocate(...)` di task `shadowSdk`, plus rule R8 di `consumer-rules-single.pro` bila library memakai refleksi.
4. Jalankan `tools/regression.sh` (semua langkah) dan uji manual di bagian 3.
5. Naikkan versi PATCH, catat di `CHANGELOG.md`, lalu rilis sesuai bagian 5.

Library di dalam AAR sudah digeser namanya, jadi scanner dependency di sisi app tidak akan mengenalinya dari nama class. Acuan komponen untuk client adalah `assets/dolphin-livechat/sbom.cdx.json` di dalam AAR.

---

## 5. Versi dan pencatatan rilis

Versi mengikuti Semantic Versioning dan ditulis di satu tempat: `sdkVersion` di `version.properties`. Aturan naik versi ada di [CHANGELOG.md](../CHANGELOG.md): PATCH untuk perbaikan bug dan keamanan (termasuk upgrade library karena CVE), MINOR untuk fitur yang kompatibel, MAJOR bila aplikasi harus mengubah kode.

Setiap rilis:

- [ ] Naikkan `sdkVersion` di `version.properties`
- [ ] Pindahkan isi "Belum dirilis" di `CHANGELOG.md` ke versi baru, beri tanggal
- [ ] `tools/regression.sh` lulus semua langkah (termasuk device) dan uji manual bagian 3 selesai
- [ ] Catat SHA-256 AAR: `shasum -a 256 build/outputs/aar-single/dolphin-livechat-<versi>.aar`
- [ ] Commit, lalu tag `v<versi>` (`git tag -a v<versi> -m "<versi>"`)
- [ ] Kirim ke client: AAR, SHA-256, entri changelog, `docs/CVE_SCAN.md`
