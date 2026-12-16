# Notulen AI

Aplikasi Android buatan **Geochem Survey** untuk siapa saja yang perlu membuat notulen rapat: kantor, klien, proyek, RT/RW, keluarga, atau pribadi.

**Rekam rapat → AI membuat transkrip, ringkasan, dan notulen → bagikan ke WhatsApp, Word, PDF, atau Google Drive.**

AI yang dipakai: **Google Gemini API**, dengan API key gratis dari Google AI Studio.

[**Unduh versi terbaru →**](https://github.com/Venuz173/NotulenAI/releases/latest)

---

## Fitur

| Fitur | Keterangan |
|---|---|
| Rekam rapat | Tetap merekam walau layar mati, bisa dijeda. Tidak butuh internet. Sekitar 14 MB per jam. |
| Meter suara | Peringatan bila suara terlalu pelan, pecah, atau bising. Ada **Uji mikrofon 10 detik**. |
| Teks langsung | Pratinjau teks tiap ±30 detik saat merekam (butuh internet, bisa dimatikan). |
| Catatan notulis | Tandai momen penting saat rapat; ditandai kuning di pemutar dan dipastikan masuk notulen. |
| Hasil rapat | Tab **Ringkasan** (ringkasan, keputusan, tindak lanjut dengan centang, hal yang perlu dipastikan), **Notulen**, dan **Transkrip** dengan waktu yang bisa diketuk untuk memutar. |
| Pemutar | Gelombang suara, maju/mundur 10 detik, kecepatan 0,75–2×. |
| Bentuk notulen | Otomatis, Notulen resmi, Ringkas, atau Rapat warga. Bahasa rapat Indonesia, campur, Inggris, atau daerah. |
| Tanya AI | Tanyakan apa saja tentang isi rapat; jawaban menunjuk ke detik rekaman. |
| Jenis rapat | Buat, ubah warna, hapus. Satu rapat boleh punya beberapa jenis. Beranda bisa disaring per jenis. |
| Kamus ejaan | Belajar dari koreksi Anda, nama peserta, dan kontak yang Anda pilih. |
| Bagikan & ekspor | Kirim teks, salin, PDF, Word (.docx), TXT, file rekaman, simpan ke Google Drive. |
| Impor audio | Dari tombol impor, menu **Bagikan** (WhatsApp, File, Telegram), atau **Buka dengan**. Beberapa file sekaligus jadi beberapa rapat. |
| Proses di latar belakang | Proses AI tetap jalan saat layar mati atau pindah aplikasi, dengan persentase di layar dan notifikasi. Koneksi putus dicoba ulang otomatis; **Coba lagi** melanjutkan dari tahap terakhir. |
| Tampilan | Tema Glass atau Polos, huruf Inter. |
| Pembaruan | Versi GitHub memeriksa rilis baru sekali sehari dan bisa memasangnya langsung. |

## Memasang

1. Unduh **`NotulenAI-1.1.0.apk`** dari halaman [Releases](https://github.com/Venuz173/NotulenAI/releases/latest) di HP.
2. Buka file tersebut. Bila diminta, izinkan **Instal aplikasi tidak dikenal** untuk browser atau pengelola file Anda.
3. Ketuk **Instal**. Bila Google Play Protect bertanya, pilih **Tetap instal**.

Syarat: Android 8.0 atau lebih baru.

> **Pengguna v1.0:** v1.1 memakai nama paket dan kunci tanda tangan baru, jadi terpasang sebagai aplikasi terpisah. Ekspor notulen penting dari v1.0 dulu, lalu hapus v1.0.

## Pengaturan awal

1. Buat API key gratis di **https://aistudio.google.com/apikey** (login akun Google → **Create API key** → salin).
2. Di aplikasi: **⋮ → Pengaturan**, tempel API key, tekan **Uji**.
3. Opsional: isi nama organisasi dan nama notulis.

Langganan Google AI Pro, ChatGPT Plus, atau Claude Pro tidak menambah kuota API key. Kuota gratis Gemini cukup untuk rapat harian; bila kurang, aktifkan billing di AI Studio.

## Privasi

- Rekaman, notulen, dan kamus ejaan disimpan di HP. Tidak ada server Notulen AI dan tidak ada pelacakan.
- Saat diproses, rekaman dikirim ke Google Gemini memakai API key Anda, lalu dihapus dari server Gemini setelah transkrip selesai.
- Di paket gratis Gemini, Google dapat memakai data untuk meningkatkan layanannya. Untuk rapat rahasia, aktifkan billing di AI Studio.
- Beri tahu peserta bahwa rapat direkam.

## Untuk pengembang

| Modul | Isi |
|---|---|
| `core/` | Kotlin Multiplatform (Android + JVM untuk tes): model data, prompt, klien Gemini, penyimpanan, kamus, Markdown, DOCX, cek pembaruan. Siap dipakai ulang untuk iOS. |
| `app/` | Aplikasi Android (Jetpack Compose): perekam, layar, ekspor PDF, pemasang pembaruan. |
| `app/src/github`, `app/src/play` | Flavor: `github` bisa memasang pembaruan sendiri, `play` tidak. |

Build (JDK 17):

```
./gradlew :core:jvmTest
./gradlew :app:assembleGithubDebug
```

Rilis ditandatangani di laptop pengembang. `keystore.properties` dan file `.jks` tidak pernah masuk repositori.

Kode lama v1.0 tersimpan di `legacy/v1.0/` sebagai arsip.

---

© 2026 Geochem Survey
