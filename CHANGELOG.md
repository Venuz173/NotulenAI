# Catatan rilis

## 1.1.1 (16 Desember 2026)

Perbaikan proses AI yang gagal dengan pesan "Tidak ada koneksi internet" pada rapat panjang.

**Diperbaiki**
- Proses AI kini berjalan sebagai layanan latar depan dengan notifikasi, jadi tetap jalan saat layar mati atau pindah aplikasi.
- Koneksi yang putus sebentar dicoba ulang otomatis (3 kali). Bila tetap gagal, **Coba lagi** melanjutkan dari tahap terakhir: transkrip yang sudah jadi tidak diulang, dan file yang sudah diunggah ke Gemini dipakai lagi.

**Baru**
- Persentase progres untuk semua tahap (unggah, transkrip, menyusun notulen), di layar rapat, Beranda, dan notifikasi.
- Transkrip sementara bisa dibaca di tab Transkrip selagi diproses.
- Notulen AI muncul di menu **Bagikan** dan **Buka dengan** untuk file audio, misalnya rekaman dari WhatsApp. Beberapa file sekaligus jadi beberapa rapat.
- Pengaturan → Proses di latar belakang: cek dan buka pengaturan baterai Notulen AI ("Tidak dibatasi").

## 1.1.0 (15 Desember 2026)

Tampilan dan isi aplikasi dibangun ulang.

**Baru**
- Tampilan baru: tema Glass atau Polos, warna biru, huruf Inter, logo baru.
- Layar hasil rapat dengan tab Ringkasan, Notulen, dan Transkrip. Tindak lanjut bisa dicentang.
- Pemutar dengan gelombang suara, maju/mundur 10 detik, dan kecepatan 0,75–2×. Waktu di transkrip bisa diketuk.
- Meter suara saat merekam dengan peringatan, plus Uji mikrofon 10 detik.
- Teks langsung saat merekam (bisa dimatikan).
- Pilihan bentuk notulen (Otomatis, Notulen resmi, Ringkas, Rapat warga), bahasa rapat, dan pembedaan pembicara.
- Tanya AI tentang isi rapat.
- Jenis rapat yang bisa ditambah, diubah, dan dihapus; satu rapat boleh punya beberapa jenis; saring di Beranda.
- Kamus ejaan yang belajar dari koreksi, nama peserta, dan kontak pilihan.
- Bagikan & ekspor: teks, salin, PDF, Word, TXT, file rekaman, Google Drive.
- Cari rapat (menu ⋮), halaman Tentang aplikasi, dan cek pembaruan otomatis dari GitHub.

**Berubah**
- Untuk semua pengguna, bukan hanya satu perusahaan. Pengaturan "Nama organisasi" kini opsional.
- Nama paket baru `com.geochem.notulenai`. v1.0 perlu dihapus manual setelah notulennya diekspor.
