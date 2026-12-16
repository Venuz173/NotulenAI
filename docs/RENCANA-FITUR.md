# Rencana Fitur Notulen AI (v1.1)

Daftar ini mengumpulkan semua perubahan yang sudah disepakati. Sesuai keputusan 14 Des 2026, **kode app belum diubah**: semua fitur di sini diterapkan sekaligus setelah daftar lengkap.

Notulen AI dibuat oleh **Geochem Survey** dan ditujukan untuk siapa saja: rapat kantor, klien, RT/RW, keluarga, sampai catatan pribadi. Jadi teks bawaan di app tidak boleh mengasumsikan pengguna adalah karyawan PT Geochem.

Pratinjau tampilan: [`mockup/index.html`](../mockup/index.html) (buka di browser).

Status: ✅ sudah ada di mockup · ⏳ belum di mockup · ❓ perlu keputusan

---

## 1. Layar Hasil rapat ✅

| Perubahan | Catatan untuk kode |
|---|---|
| Notulen dan transkrip tampil rapi (judul, tabel, daftar), bukan Markdown mentah | Render Markdown ke tampilan baca; mode edit tetap teks Markdown |
| Tombol utama mengikuti keadaan: *Proses dengan AI* sebelum diproses, *Word · Drive · Bagikan* sesudahnya | Bilah aksi di bawah layar; *Proses ulang* dan *Susun ulang* pindah ke menu ⋮ |
| Tab Notulen/Transkrip memakai segmented button | `MaterialButtonToggleGroup` |
| Simpan otomatis saat mengedit, dengan keterangan "Tersimpan ✓" | Hapus tombol *Simpan perubahan* |
| Label waktu di transkrip bisa diketuk untuk memutar rekaman dari detik itu | |

## 2. Tampilan dan logo ✅

- Palet biru: navy `#0B2E59` (app bar), `#081F3D` (status bar), biru `#176DB5` (tombol utama), `#D9ECF8` (wadah), cyan `#65D6EA` (aksen), latar `#F2F9FD`. Merah rekam `#C0392B` tetap. Ubah `res/values/colors.xml` dan `themes.xml`.
- Logo sendiri (opsi C): kertas dibelah dua potongan diagonal membentuk huruf N, kilau cyan sebagai tanda AI. Sumber: [`mockup/assets/notulenai-icon.svg`](../mockup/assets/notulenai-icon.svg). Tidak memakai logo Geochem.
- Untuk kode: ikon peluncur adaptif (foreground + background), dan versi siluet putih satu warna untuk ikon notifikasi rekaman.

## 3. Jenis rapat ✅

- **Pengguna bebas menambah, mengubah nama/warna, dan menghapus jenis rapat** (Pengaturan → Jenis rapat, atau tombol *+ Jenis baru* langsung saat memilih jenis). Tersedia 8 warna.
- Jenis bawaan untuk pengguna baru: **Kantor, Klien, Proyek, RT/RW, Keluarga, Pribadi**. Semua boleh dihapus.
- **Satu rapat boleh punya beberapa jenis.** Dipilih di layar Rekam atau di dialog *Ubah info rapat*.
- Menghapus jenis meminta konfirmasi dan menyebut jumlah rapat yang memakainya. Rapatnya tidak terhapus, hanya labelnya dilepas.
- Beranda: chip filter per jenis (dengan jumlah rapat), plus tampilan **Terbaru / Per jenis**. Di tampilan *Per jenis*, rapat dengan beberapa jenis muncul di setiap kelompoknya. Rapat tanpa jenis masuk kelompok "Tanpa jenis".
- Untuk kode: field `types: List<String>` di `Meeting` (`Model.kt`); daftar jenis dan warnanya disimpan di preferensi. Rapat lama dari v1.0 masuk "Tanpa jenis".
- Ide lanjutan: jenis rapat dikirim ke AI sebagai konteks, supaya notulen rapat keluarga atau RT tidak ditulis sekaku notulen perusahaan.

## 4. Kamus ejaan ✅

Pertanyaan: apakah ejaan bisa memakai kamus keyboard atau HP pengguna?

- **Kamus keyboard (Gboard, SwiftKey, Samsung Keyboard) tidak bisa dibaca.** Kata yang dipelajari keyboard disimpan di dalam aplikasi keyboard itu sendiri. Kamus pengguna bawaan Android (`UserDictionary`) sejak Android 6 hanya boleh diakses oleh keyboard dan pemeriksa ejaan bawaan, bukan aplikasi lain.
- Sebagai gantinya, Notulen AI punya **kamus ejaan sendiri** yang tersimpan hanya di HP dan dikirim ke AI sebagai daftar istilah:
  - **Belajar dari koreksi**: saat pengguna membetulkan kata di transkrip/notulen (mis. "Slumberjer" → "Schlumberger"), app menawarkan *Tambahkan ke kamus ejaan?*
  - **Ingat nama peserta**: nama yang pernah diisi di kolom Peserta otomatis masuk kamus dan muncul sebagai saran "Sering ikut" saat rapat baru.
  - **Pilih dari kontak**: memakai pemilih kontak bawaan Android. Hanya kontak yang dipilih yang dibaca, sehingga app tidak perlu izin membaca seluruh kontak.
  - Kamus tetap bisa diisi manual.
- Pengaturan "Nama perusahaan" diganti **"Nama organisasi (opsional)"**. Daftar istilah bawaan khusus Geochem dihapus dari pengaturan awal; pengguna Geochem mengisinya sendiri (atau disediakan tombol "muat contoh istilah survei").

## 5. Cek pembaruan dari GitHub ✅

Alur di app:
1. Menu ⋮ → *Cek pembaruan*, juga di Pengaturan dan Tentang. Opsi cek otomatis saat app dibuka (paling sering sekali sehari) dengan banner di Beranda bila ada versi baru.
2. App membaca `https://api.github.com/repos/<akun>/<repo>/releases/latest`, membandingkan `tag_name` dengan `versionName`.
3. Bila ada versi baru: tampilkan catatan rilis dan ukuran → *Unduh & pasang* (DownloadManager) → buka pemasang Android lewat `FileProvider`.
4. Tidak ada data rapat yang dikirim, hanya membaca nomor versi.

Syarat teknis:
- **Kunci penandatangan tetap.** Saat ini APK ditandatangani dengan kunci *debug*. GitHub Actions membuat kunci debug baru setiap build, sehingga APK hasil CI **tidak bisa memperbarui** APK yang sudah terpasang. Perlu satu keystore rilis yang disimpan sebagai GitHub Secret dan tidak pernah di-commit. Pengguna v1.0 perlu uninstall sekali saat pindah ke APK bertanda tangan rilis.
- Workflow CI: build saat push tag `v*`, tandatangani dengan keystore dari Secrets, lampirkan APK ke GitHub Release.
- `versionCode` naik setiap rilis, `versionName` sama dengan tag (mis. `1.1.0`).
- Repo atau setidaknya Releases harus publik. Repo privat butuh token, dan token tidak boleh ditanam di APK.
- Izin: `REQUEST_INSTALL_PACKAGES` (hanya di versi GitHub, lihat bagian 7).
- Tambah `*.apk`, `*.jks`, `*.keystore` ke `.gitignore`. APK dibagikan lewat Releases, bukan di-commit.

## 6. Tentang aplikasi ✅

Logo, nama, tagline, **"© 2026 Geochem Survey"** (cukup sekali, di bawah logo), versi dan build, *Cek pembaruan*, *Catatan rilis*, tautan kode sumber dan *Laporkan masalah* (GitHub Issues), *Privasi data*, *Lisensi pustaka open source* (termasuk lisensi font Inter), model AI yang dipakai, dan Android minimal.

## 7. Distribusi: GitHub dan Play Store

Rekomendasi: **keduanya, bertahap.** GitHub Releases dulu (cepat, gratis, untuk pemakaian internal dan uji coba), Play Store setelah app stabil dan siap dipakai umum.

Fakta penting per Desember 2026:
- **Verifikasi developer Android sudah berlaku di Indonesia sejak 30 Sep 2026** untuk app yang dipasang dari toko aplikasi yang ikut program ini (termasuk Google Play). APK yang dipasang langsung (mis. dari GitHub) *belum* wajib, tetapi Google berencana memperluasnya ke semua app pada 2027. Jadi daftarkan developer dan nama paket dari sekarang.
  - Akun *limited distribution*: gratis, tanpa KTP, maksimal 50 perangkat. Cukup untuk uji coba internal.
  - Akun penuh: US$25. Individu perlu identitas resmi berfoto dan bukti alamat; organisasi perlu nomor D-U-N-S (gratis, bisa sampai ±28 hari) dan situs terverifikasi.
- **Play Console**: biaya pendaftaran sekali US$25. Akun pribadi yang dibuat setelah 13 Nov 2023 wajib uji tertutup dengan minimal 12 penguji selama 14 hari berturut-turut sebelum boleh rilis produksi. Untuk app yang diterbitkan atas nama Geochem Survey, pakai **akun organisasi** (perlu D-U-N-S); mulai urus D-U-N-S lebih awal. App di Play otomatis terdaftar untuk verifikasi developer.
- **Versi Play tidak boleh memperbarui dirinya sendiri dari GitHub.** Kebijakan Play melarang self-update di luar Play dan membatasi izin `REQUEST_INSTALL_PACKAGES`. Solusi: dua varian build (*product flavor*):
  - `github`: dengan menu Cek pembaruan dari GitHub Releases.
  - `play`: tanpa pengunduh APK; pembaruan lewat Play (bisa memakai Play In-App Updates).
- **Kunci tanda tangan sama untuk kedua varian** (unggah kunci rilis sendiri ke Play App Signing), supaya pengguna bisa pindah dari versi GitHub ke versi Play tanpa uninstall.
- Persiapan Play: URL kebijakan privasi (rekaman dikirim ke Google Gemini), formulir *Data safety*, deklarasi foreground service mikrofon, dan target API level sesuai aturan Play yang berlaku saat rilis.

Sumber: [Android developer verification](https://developer.android.com/developer-verification), [FAQ verifikasi](https://developer.android.com/developer-verification/guides/faq), [Limited distribution](https://developer.android.com/developer-verification/guides/limited-distribution), [Syarat uji tertutup Play](https://support.google.com/googleplay/android-developer/answer/14151465), [Kebijakan Device and Network Abuse](https://support.google.com/googleplay/android-developer/answer/9888379), [Izin REQUEST_INSTALL_PACKAGES](https://support.google.com/googleplay/android-developer/answer/12085295).

## 8. Cek kualitas suara dan teks langsung saat merekam ✅

Tujuan: notulis tahu **selama rapat** kalau suara tidak terekam jelas, bukan baru ketahuan setelah rapat selesai.

Tiga lapis, dari yang paling murah:

| Fitur | Cara kerja | Internet | Biaya kuota Gemini |
|---|---|---|---|
| **Meter suara + peringatan** | Membaca level suara dari mikrofon tiap ±0,1 detik. Peringatan bila terlalu pelan ("dekatkan HP ke pembicara"), terlalu keras/pecah, atau bising latar terus-menerus. | Tidak perlu | Tidak ada |
| **Uji mikrofon 10 detik** | Sebelum rapat, rekam 10 detik lalu kirim ke Gemini. App menampilkan kalimat yang terdengar dan penilaian (jelas / pelan / bising). | Perlu | 1 permintaan |
| **Teks langsung** | Selama merekam, potongan audio ±30 detik dikirim ke Gemini dan teksnya muncul di layar Rekam (terlambat ±30–60 detik). Bagian yang sulit didengar ditandai kuning. Bisa dimatikan. | Perlu | ±1 permintaan per 30 detik (rapat 1 jam ≈ 120) |

- Transkrip final **tetap dibuat dari rekaman utuh** setelah rapat, karena AI lebih akurat bila mendengar seluruh percakapan (konteks, nama, istilah). Teks langsung hanya pratinjau.
- Rekaman tidak pernah bergantung pada internet: kalau sinyal putus, teks langsung berhenti tetapi rekaman jalan terus.
- Untuk kode: ganti perekaman ke `AudioRecord` (PCM) + encoder AAC supaya level dan bising bisa dihitung, lalu simpan potongan per 30 detik untuk teks langsung. Alternatif lebih sederhana: `MediaRecorder.getMaxAmplitude()` untuk meter dan `setNextOutputFile()` (API 26+) untuk memecah file.
- Perlu dicek saat coding: batas permintaan per menit/per hari Gemini gratis, karena teks langsung menambah ±120 permintaan per jam rapat. Jika sering kena batas, perpanjang potongan menjadi 60 detik.
- Alternatif yang **tidak** disarankan:
  - Pengenal suara bawaan Android (`SpeechRecognizer`): gratis, tetapi berhenti sendiri saat ada jeda, bisa berebut mikrofon dengan perekam, dan lemah untuk istilah teknis.
  - Gemini Live API (streaming sungguhan): teks lebih cepat muncul, tetapi koneksi dan tarifnya berbeda. Bisa dievaluasi nanti jika jeda 30 detik dirasa terlalu lama.

## 9. Ide dari contoh alat perekam AI (video Flexinc Note) ✅

Alat di video adalah kartu perekam yang menempel di HP, dengan app untuk transkrip, ringkasan, peta pikiran, terjemahan, dan ekspor. Yang diambil untuk Notulen AI:

| Dari video | Di Notulen AI | Status |
|---|---|---|
| Lembar *Select Summary Template* sebelum diproses | Lembar **Proses dengan AI**: pilih bentuk notulen (Otomatis, Notulen resmi, Ringkas, Rapat warga), bahasa rapat, dan **bedakan pembicara** | ✅ mockup |
| Peringatan "bahasa rekaman harus sama dengan bahasa audio" | Pilihan bahasa rapat, termasuk campuran Indonesia–Inggris | ✅ mockup |
| Pemutar dengan gelombang suara, mundur/maju 10 detik | Pemutar dengan gelombang suara, ±10 detik, kecepatan 0,75–2×, penanda kuning di posisi catatan notulis | ✅ mockup |
| Tombol *Ask AI* | **Tanya AI**: tanya jawab tentang isi rapat ini saja (mis. "Apa saja tugas Budi?", "Buat draf email ke klien"), jawaban disertai tautan ke detik rekaman | ✅ mockup |
| Menu ekspor (salin, TXT, Markdown, DOCX, PDF, audio) | Lembar **Bagikan & ekspor**: kirim teks, salin notulen/transkrip, PDF, Word, TXT, file rekaman | ✅ mockup |
| Ikon cari di daftar file | **Cari rapat** di menu ⋮ Beranda; kolom cari muncul di atas daftar (judul; nanti juga peserta dan isi notulen). Tidak ada ikon cari terpisah supaya app bar tetap bersih | ✅ mockup |
| Tab *Mind map* | Peta pikiran dari notulen | ⏳ nanti (v1.2) |
| Terjemahkan ringkasan | Terjemahkan notulen ke bahasa lain | ⏳ nanti (v1.2) |
| Perekam fisik terpisah | Tidak diambil. Sebagai gantinya: saran posisi HP dan uji mikrofon. Ide lanjutan: pilihan mikrofon eksternal (USB-C/kabel) | ⏳ ide |
| Rekam panggilan telepon (label CALL) | **Tidak diambil**: Android tidak mengizinkan app biasa merekam suara panggilan telepon | ✖ |
| Pilihan model AI (GPT-5) | Tidak diambil: sudah diputuskan Gemini saja untuk v1.1 | ✖ |

## 10. Tema Glass, layar Hasil yang lebih bersih, font mirip iPhone ✅

Di mockup ada tombol **Tema: Glass | Material** untuk membandingkan.

**Tema Glass**
- Latar gradasi lembut biru–cyan–lavender; app bar, bilah bawah, kartu, lembar bawah, dan dialog berupa kaca buram (putih transparan + blur + garis tepi terang).
- Teks gelap di atas kaca terang (bukan teks putih di atas navy), supaya kontras tetap aman. Tombol utama tetap biru solid `#176DB5`, tombol rekam tetap merah.
- Untuk kode (Android, XML Views):
  - Blur latar belakang **tidak tersedia bawaan** untuk view biasa. Android 12+ bisa memburamkan latar di belakang dialog dan lembar bawah (`blurBehindRadius`); untuk app bar dan bilah bawah perlu pustaka (mis. BlurView, Apache-2.0).
  - Android 8–11: kaca tanpa blur (putih transparan saja). Tampilan tetap rapi.
  - Blur hanya untuk bilah, lembar, dan dialog, bukan setiap kartu di daftar, supaya tidak boros baterai.
  - Teks hanya ditaruh di atas kaca dengan keburaman ≥60% putih; cek ulang kontras di HP sungguhan.
  - Tambah pilihan **Tampilan: Glass / Polos** di Pengaturan untuk HP lama atau pengguna yang tidak suka efek transparan.

**Layar Hasil rapat (lebih bersih)**
- Judul besar di atas konten; judul kecil muncul di app bar saat digulir (gaya iPhone).
- Info rapat diringkas jadi satu baris (tanggal · jam · durasi) + avatar inisial peserta. Tempat, daftar peserta, agenda, dan notulis disembunyikan di **Detail ▾**.
- Pemutar di satu kartu; catatan notulis jadi chip kuning yang bisa diketuk untuk memutar dari detik itu.
- Tiga tab: **Ringkasan** (baru, default) · Notulen · Transkrip.
  - Ringkasan berisi kartu: ringkasan singkat, **Keputusan**, **Tindak lanjut** (daftar centang dengan PIC dan tenggat), **Perlu dipastikan**. Dibuat dari notulen yang sama, tanpa panggilan AI tambahan.
  - Notulen: tabel identitas rapat diganti daftar label–isi, tabel lain tanpa garis kotak.
- Bilah bawah tinggal dua tombol: **Simpan ke Drive** dan **Bagikan & ekspor** (Word pindah ke lembar ekspor).
- Centang tindak lanjut disimpan per rapat. Ide lanjutan: daftar "Tugas saya" lintas rapat.

**Font**
- Font iPhone (SF Pro) **tidak boleh** dipakai di app Android: lisensi Apple hanya mengizinkannya untuk app di perangkat Apple.
- Pengganti: **Inter** (lisensi OFL, gratis untuk app komersial), desainnya sangat mirip SF Pro dan juga dipakai di geochemsurvey.com. Angka timer memakai angka lebar sama (tabular) supaya tidak bergoyang.
- Untuk kode: sertakan Inter di `res/font` (±300–800 KB) atau pakai *downloadable fonts* Google (APK tidak bertambah, tetapi butuh Google Play Services).
- Catatan mockup: Inter (`InterVariable.woff2`, ±350 KB) disimpan di `mockup/assets/fonts/` bersama lisensinya, dan disisipkan langsung ke `index.html` supaya tampil juga tanpa internet. File woff2 yang sama bisa dipakai lagi saat coding (Android butuh format TTF/OTF, ambil dari rilis resmi Inter).

---

## 11. Arsitektur siap-iOS

Keputusan 15 Des 2026: v1.1 tetap app Android native, tetapi logika dipisah ke modul yang nanti bisa dipakai bersama oleh app iOS (Kotlin Multiplatform). App iOS belum dibuat.

Susunan modul:

| Modul | Isi | Boleh memakai |
|---|---|---|
| `core` (Kotlin Multiplatform, untuk sekarang target Android saja) | Model data rapat dan jenis rapat, prompt AI, klien Gemini (unggah audio, transkrip, notulen, teks langsung, Tanya AI), pengolah Markdown, ringkasan (keputusan/tindak lanjut), kamus ejaan, pembuat Word (.docx), cek versi GitHub | Hanya Kotlin murni + pustaka multiplatform: Ktor (internet), kotlinx.serialization (JSON), kotlinx.coroutines, kotlinx-datetime, Okio (file). **Tidak boleh** ada `android.*` atau `java.*` |
| `app` (Android) | Semua layar, layanan perekam latar belakang, meter suara, izin, notifikasi, berbagi file, Drive, penyimpanan pengaturan | Android SDK |
| `iosApp` (nanti, SwiftUI) | Layar iOS, perekam (AVAudioSession), berbagi | Memanggil `core` |

Hal yang berubah dari kode v1.0:
- `GeminiClient.kt`: `HttpURLConnection` + `org.json` → Ktor + kotlinx.serialization.
- `DocxWriter.kt`: `java.util.zip` → pustaka ZIP multiplatform atau penulis ZIP sederhana sendiri di `core`.
- `Model.kt`, `Prompts.kt`, `Util.kt`: pindah ke `core`; `SimpleDateFormat`/`java.io.File` → kotlinx-datetime/Okio.
- Bagian yang beda per platform (lokasi file, pengaturan, perekam) ditulis sebagai *interface* di `core` dan diisi oleh `app`.

Catatan untuk iOS nanti (belum dikerjakan):
- Hanya lewat App Store (uji coba lewat TestFlight); menu *Cek pembaruan* GitHub tidak dipakai di iOS.
- Apple Developer Program US$99/tahun, butuh Mac + Xcode (atau runner macOS di CI). Akun organisasi juga butuh D-U-N-S.
- Rekaman wajib berhenti saat ada telepon masuk dan dilanjutkan sesudahnya.
- Pastikan aturan App Store terbaru soal izin mengirim data pribadi ke AI pihak ketiga (Gemini) sebelum mendaftar.

---

## Sudah diputuskan

| Hal | Keputusan |
|---|---|
| Opsi LLM selain Gemini | **Ditunda (14 Des 2026). v1.1 memakai Gemini saja.** Gemini menerima rekaman audio panjang langsung dan mengerjakan transkrip + notulen dengan satu API key gratis. Claude API tidak menerima audio (hanya teks, gambar, PDF), jadi hanya bisa dipakai untuk tahap menyusun notulen, dengan API key dan tagihan terpisah. Kode disiapkan dengan antarmuka penyedia AI supaya mudah ditambah nanti. |
| Jenis rapat | Bisa ditambah, diubah, dihapus; satu rapat boleh beberapa jenis (14 Des 2026). |
| Pembuat app | "Dibuat oleh Geochem Survey", app untuk umum (14 Des 2026). |
| Versi web | **Tidak dibuat dan tidak direncanakan** (15 Des 2026). Notulen AI adalah app HP: rilis awal APK Android. |
| Repo GitHub | `Venuz173/NotulenAI`, publik (15 Des 2026). |
| Nama paket | `com.geochem.notulenai` (15 Des 2026). Pengguna v1.0 (`com.geochem.notulen`) harus memasang ulang. |
| Tanda tangan APK | Kunci rilis dibuat dan disimpan di laptop, di luar repo; APK rilis dibangun di laptop (15 Des 2026). |
| v1.1.0 | Dirilis di GitHub 15 Des 2026. CI (tes `core` + APK debug) aktif. |
| Persiapan iOS | Logika dipisah ke modul `core` siap-iOS sejak v1.1 (15 Des 2026). Lihat bagian 11. |

## Perlu keputusan ❓

Tidak ada. Repo, nama paket, dan cara menandatangani APK sudah diputuskan (lihat tabel di atas).

## Usulan UI yang belum di mockup ⏳

- Kolom isian dengan label mengambang (`TextInputLayout`) di layar Rekam, Pengaturan, dan dialog.
- ✅ Chip cepat untuk catatan notulis (v1.1).
- ✅ Ikon Material (v1.1).
- ✅ Tampilkan/sembunyikan API key dan pilihan model (v1.1).
- ✅ Progres unggah dalam persen (v1.1).
- Mode gelap.

## Revisi v1.1.1 ✅

Dikumpulkan 16 Des 2026, lalu dikode dan dirilis sebagai **v1.1.1** pada hari yang sama.

### R1. Proses AI tetap jalan saat layar mati atau pindah aplikasi ✅
Masalah (dilaporkan 16 Des 2026): rekaman 35 menit sudah lewat tahap transkrip, lalu gagal di "Menyusun notulen…" dengan pesan "Tidak ada koneksi internet". Penyebab paling mungkin: proses berjalan sebagai tugas biasa di dalam app, sehingga Android memutus internetnya saat app ditinggal atau layar mati. Bukan karena saldo atau API key.
- Proses berjalan sebagai layanan latar depan dengan notifikasi progres.
- Coba ulang otomatis beberapa kali bila koneksi putus sebentar.
- Tombol "Coba lagi" di dialog gagal melanjutkan dari tahap terakhir (transkrip yang sudah tersimpan tidak diulang).
- Petunjuk di app untuk mengatur baterai Notulen AI ke "Tidak dibatasi" (Xiaomi, Samsung, dan lain-lain).

### R2. Persentase progres ✅
- Satu bar dan satu angka total untuk semua tahap: unggah (pasti), Gemini membaca audio, transkrip, menyusun notulen.
- Persentase transkrip diperkirakan dari teks yang sudah masuk (Gemini dipanggil secara streaming) dibanding perkiraan panjang dari durasi rekaman (sekitar 120–150 kata per menit). Angka ditahan maksimal 99% sampai selesai.
- Angka yang sama tampil di notifikasi.
- Bonus streaming: transkrip bisa dibaca di tab Transkrip selagi diproses, dan koneksi lebih jarang putus.

### R3. Notulen AI muncul di menu "Bagikan" dan "Buka dengan" ✅
Diminta 16 Des 2026: rekaman suara di WhatsApp (mis. `Voice 261215_101323.m4a`, 67 MB) bisa langsung dikirim ke Notulen AI.
- Daftarkan app untuk menerima file audio (`ACTION_SEND` dan `ACTION_SEND_MULTIPLE` dengan `audio/*`) supaya muncul di daftar "Bagikan" WhatsApp, File Manager, Telegram, dan lain-lain.
- Daftarkan app untuk membuka file audio (`ACTION_VIEW` dengan `audio/*`) supaya muncul di "Buka dengan".
- Saat file diterima: salin ke penyimpanan app, buat rapat baru (judul dari nama file, durasi dibaca otomatis), lalu buka layar rapat. Pengguna mengisi jenis rapat/peserta bila perlu, lalu tekan "Proses dengan AI".
- Beberapa file sekaligus: masing-masing jadi satu rapat.
- Yang dipasang di v1.1.1 hanya `audio/*`. File yang dikirim aplikasi lain sebagai `application/octet-stream` atau video belum diterima; tambahkan nanti bila ada laporan.
- Catatan: di "Buka dengan", pilih "Sekali" (Once). "Selalu" membuat semua audio terbuka di Notulen AI.

### Sisa usulan lama
- Mode gelap.
- Kolom isian dengan label mengambang.
