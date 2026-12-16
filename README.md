<div align="center">

<img src="docs/assets/hero.png" alt="Notulen AI: rekam rapatnya, notulennya jadi sendiri" width="100%">

<br>

[![Versi](https://img.shields.io/github/v/release/Venuz173/NotulenAI?style=for-the-badge&color=176DB5&label=versi)](https://github.com/Venuz173/NotulenAI/releases/latest)
[![Unduhan](https://img.shields.io/github/downloads/Venuz173/NotulenAI/total?style=for-the-badge&color=0B2E59&label=unduhan)](https://github.com/Venuz173/NotulenAI/releases)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#-pasang-dalam-1-menit)
[![Google Gemini](https://img.shields.io/badge/AI-Google%20Gemini-8E75B2?style=for-the-badge&logo=googlegemini&logoColor=white)](https://aistudio.google.com/apikey)
[![Build](https://img.shields.io/github/actions/workflow/status/Venuz173/NotulenAI/build.yml?branch=main&style=for-the-badge&label=build)](https://github.com/Venuz173/NotulenAI/actions)

### [⬇️ Unduh APK terbaru](https://github.com/Venuz173/NotulenAI/releases/latest)

[Fitur](#-fitur) · [Pasang](#-pasang-dalam-1-menit) · [Pengaturan awal](#-pengaturan-awal) · [Privasi](#-privasi) · [Tanya jawab](#-tanya-jawab)

</div>

---

Notulen AI adalah aplikasi Android buatan **Geochem Survey** untuk siapa saja yang perlu membuat notulen: rapat kantor, klien, proyek, RT/RW, keluarga, atau pribadi. Cukup rekam rapatnya; AI menuliskan transkrip, ringkasan, keputusan, dan tindak lanjutnya.

<table>
<tr>
<td width="33%" valign="top">

### 🎙️ 1. Rekam
Tekan **Rekam rapat** dan taruh HP di meja. Tetap merekam walau layar mati, dan tidak butuh internet. Bisa juga memakai rekaman dari WhatsApp atau aplikasi lain.

</td>
<td width="33%" valign="top">

### ✨ 2. Biarkan AI bekerja
Google Gemini membuat transkrip lengkap dengan nama pembicara, lalu menyusun notulen. Persentase progres tampil di layar dan notifikasi.

</td>
<td width="33%" valign="top">

### 📤 3. Bagikan
Kirim ke grup WhatsApp, simpan sebagai **Word** atau **PDF**, atau unggah ke **Google Drive** dalam satu ketukan.

</td>
</tr>
</table>

## 📱 Tampilan

<div align="center">
<img src="docs/assets/galeri.png" alt="Layar Beranda, hasil rapat, tindak lanjut, transkrip, dan menu Bagikan" width="100%">
<sub>Contoh rapat fiktif. Tema Glass, huruf Inter.</sub>
</div>

## 🚀 Fitur

<table>
<tr>
<td width="50%" valign="top">

**🎙️ Merekam**
- Rekam di latar belakang, bisa dijeda, sekitar 14 MB per jam
- **Meter suara** memberi peringatan bila suara pelan, pecah, atau bising
- **Uji mikrofon** 10 detik sebelum rapat dimulai
- **Teks langsung** selama rapat (bisa dimatikan)
- **Catatan notulis**: tandai momen penting, dijamin masuk notulen

</td>
<td width="50%" valign="top">

**📋 Hasil rapat**
- Tab **Ringkasan**: ringkasan, keputusan, tindak lanjut dengan PIC dan tenggat yang bisa dicentang, serta hal yang perlu dipastikan
- Tab **Notulen** lengkap dan tab **Transkrip** dengan waktu yang bisa diketuk
- Pemutar dengan gelombang suara dan kecepatan 0,75–2×
- **Tanya AI** tentang isi rapat, dengan rujukan ke detik rekaman

</td>
</tr>
<tr>
<td width="50%" valign="top">

**🧠 Pintar menyesuaikan**
- Bentuk notulen: Otomatis, Notulen resmi, Ringkas, atau Rapat warga
- Bahasa rapat: Indonesia, campur Inggris, Inggris, atau daerah
- **Kamus ejaan** yang belajar dari koreksi Anda, nama peserta, dan kontak
- **Jenis rapat** berwarna; satu rapat boleh punya beberapa jenis

</td>
<td width="50%" valign="top">

**📤 Berbagi & tangguh**
- Bagikan teks, salin, **PDF**, **Word (.docx)**, TXT, file rekaman, atau **Google Drive**
- Muncul di menu **Bagikan** dan **Buka dengan** untuk file audio
- Proses AI jalan terus saat layar mati; koneksi putus dicoba ulang otomatis
- **Coba lagi** melanjutkan dari tahap terakhir, tanpa mengulang dari nol
- Cek pembaruan otomatis langsung dari GitHub

</td>
</tr>
</table>

## 📥 Pasang dalam 1 menit

1. Buka **[halaman rilis terbaru](https://github.com/Venuz173/NotulenAI/releases/latest)** di HP, lalu unduh `NotulenAI-x.y.z.apk`.
2. Buka file tersebut. Bila diminta, izinkan **Instal aplikasi tidak dikenal** untuk browser atau pengelola file Anda.
3. Ketuk **Instal**. Bila Google Play Protect bertanya, pilih **Tetap instal**.

Syarat: Android 8.0 atau lebih baru. Versi berikutnya bisa dipasang langsung dari aplikasi lewat **Pengaturan → Pembaruan**.

## 🔑 Pengaturan awal

1. Buat API key **gratis** di **[aistudio.google.com/apikey](https://aistudio.google.com/apikey)** (login akun Google → **Create API key** → salin).
2. Di aplikasi: **⋮ → Pengaturan**, tempel API key, lalu tekan **Uji**.
3. Untuk rapat panjang, buka **Pengaturan → Proses di latar belakang** dan atur baterai Notulen AI ke **Tidak dibatasi**. Ini penting di HP Xiaomi, Samsung, Oppo, dan Vivo.
4. Opsional: isi nama organisasi dan nama notulis.

> [!TIP]
> Kuota gratis Gemini cukup untuk rapat harian. Bila kurang, aktifkan billing di AI Studio.

## 🔒 Privasi

- Rekaman, notulen, dan kamus ejaan disimpan **di HP Anda**. Tidak ada server Notulen AI dan tidak ada pelacakan.
- Saat diproses, rekaman dikirim ke Google Gemini memakai API key Anda, lalu dihapus dari server Gemini setelah transkrip selesai.
- Di paket gratis Gemini, Google dapat memakai data untuk meningkatkan layanannya. Untuk rapat rahasia, aktifkan billing di AI Studio.
- Beri tahu peserta bahwa rapat direkam.

## ❓ Tanya jawab

<details>
<summary><b>Apakah benar-benar gratis?</b></summary>

Aplikasinya gratis. AI-nya memakai API key Gemini milik Anda sendiri, yang punya kuota gratis harian dari Google.
</details>

<details>
<summary><b>Saya langganan Google AI Pro / ChatGPT Plus / Claude Pro. Apakah kuotanya bertambah?</b></summary>

Tidak. Langganan aplikasi chat terpisah dari kuota API key di Google AI Studio.
</details>

<details>
<summary><b>Proses rapat panjang gagal dengan "Tidak ada koneksi internet".</b></summary>

Sejak v1.1.1 proses berjalan di latar belakang dan koneksi putus dicoba ulang otomatis. Bila masih gagal, tekan **Coba lagi**: proses lanjut dari tahap terakhir. Pastikan juga baterai Notulen AI diatur ke **Tidak dibatasi**.
</details>

<details>
<summary><b>Bagaimana memproses rekaman suara dari WhatsApp?</b></summary>

Tekan lama rekamannya di WhatsApp → **Bagikan** → pilih **Notulen AI**. Rapat baru langsung dibuat; tinggal tekan **Proses dengan AI**.
</details>

<details>
<summary><b>Saya masih memakai v1.0.</b></summary>

v1.1 memakai nama paket dan kunci tanda tangan baru, jadi terpasang sebagai aplikasi terpisah. Ekspor notulen penting dari v1.0 dulu, lalu hapus v1.0.
</details>

<details>
<summary><b>Ada versi iPhone atau web?</b></summary>

Belum ada versi iPhone; logika aplikasi sudah dipisah ke modul yang siap dipakai untuk iOS. Versi web tidak direncanakan.
</details>

<details>
<summary><b>🛠️ Untuk pengembang</b></summary>

| Modul | Isi |
|---|---|
| `core/` | Kotlin Multiplatform (Android + JVM untuk tes): model data, prompt, klien Gemini (streaming), penyimpanan, kamus, Markdown, DOCX, cek pembaruan. Siap dipakai ulang untuk iOS. |
| `app/` | Aplikasi Android (Jetpack Compose): perekam, layanan proses AI, layar, ekspor PDF, pemasang pembaruan. |
| `app/src/github`, `app/src/play` | Flavor: `github` bisa memasang pembaruan sendiri, `play` tidak. |

Build (JDK 17):

```
./gradlew :core:jvmTest
./gradlew :app:assembleGithubDebug
```

Rilis ditandatangani di laptop pengembang. `keystore.properties` dan file `.jks` tidak pernah masuk repositori. Kode lama v1.0 tersimpan di `legacy/v1.0/` sebagai arsip. Riwayat perubahan ada di [CHANGELOG.md](CHANGELOG.md).
</details>

---

<div align="center">
<sub>Dibuat oleh <b>Geochem Survey</b> · © 2026</sub>
</div>
