package com.geochem.notulen

object Prompts {

    fun transcription(m: Meeting, glossary: String): String = buildString {
        appendLine("Anda adalah transkriptor profesional untuk rapat perusahaan di Indonesia.")
        appendLine("Tugas: buat TRANSKRIP LENGKAP dari rekaman rapat terlampir.")
        appendLine()
        appendLine("Aturan:")
        appendLine("1. Tulis apa yang diucapkan apa adanya dalam bahasa aslinya (umumnya Bahasa Indonesia; istilah bahasa Inggris atau daerah ditulis seperti diucapkan). Jangan meringkas, jangan menerjemahkan, jangan menambah komentar.")
        appendLine("2. Satu baris per giliran bicara, dengan format:")
        appendLine("   [mm:ss] Nama atau Pembicara N: ucapan")
        appendLine("   Gunakan [jj:mm:ss] bila rekaman lebih dari satu jam.")
        appendLine("3. Bedakan pembicara dari suaranya. Jika nama seseorang disebut atau dipanggil dalam percakapan, gunakan nama itu secara konsisten. Jika tidak diketahui, pakai \"Pembicara 1\", \"Pembicara 2\", dan seterusnya secara konsisten.")
        appendLine("4. Kata pengisi yang tidak bermakna (eh, emm) boleh dihilangkan, tetapi jangan mengubah makna.")
        appendLine("5. Bagian yang tidak terdengar jelas ditulis [tidak jelas].")
        appendLine("6. Tulis angka, satuan, tanggal, nilai uang, dan nama tempat setepat mungkin.")
        appendLine()
        appendLine("Konteks rapat:")
        appendLine("- Judul: ${m.title.ifBlank { "-" }}")
        appendLine("- Peserta yang diketahui: ${m.participants.ifBlank { "-" }}")
        appendLine("- Agenda: ${m.agenda.ifBlank { "-" }}")
        if (glossary.isNotBlank()) {
            appendLine("- Istilah dan nama yang mungkin muncul (gunakan ejaan ini): $glossary")
        }
        appendLine()
        append("Keluarkan HANYA transkripnya, tanpa kalimat pembuka atau penutup.")
    }

    fun minutes(
        m: Meeting,
        transcript: String,
        company: String,
        notulis: String,
        english: Boolean
    ): String = buildString {
        val end = if (m.durationMs > 0) endTime(m.startTime, m.durationMs) else ""
        val waktu = if (end.isNotEmpty()) "${m.startTime} – $end WIB (perkiraan)" else "${m.startTime} WIB"

        appendLine("Anda adalah sekretaris profesional ${company.ifBlank { "perusahaan" }}.")
        appendLine("Susun NOTULEN RAPAT (Minutes of Meeting) yang rapi dan formal berdasarkan transkrip dan catatan notulis di bawah.")
        appendLine()
        appendLine("Aturan penting:")
        appendLine("- Gunakan HANYA informasi dari transkrip, catatan notulis, dan data rapat. Jangan mengarang nama, angka, tanggal, biaya, atau keputusan. Jika suatu informasi tidak ada, tulis \"-\".")
        if (english) {
            appendLine("- Tulis seluruh notulen dalam bahasa Inggris formal (English). Terjemahkan judul bagian: MINUTES OF MEETING, Agenda, Summary, Discussion, Decisions, Action Items, Open Issues, Closing; kolom tabel: Item/Details, No/Action/PIC/Due Date.")
        } else {
            appendLine("- Tulis dalam Bahasa Indonesia formal yang baik dan benar.")
        }
        appendLine("- Ringkas tetapi lengkap: setiap topik penting, angka, biaya, lokasi, tenggat, dan kesepakatan harus tercatat.")
        appendLine("- Bedakan dengan jelas KEPUTUSAN (sudah disepakati) dan TINDAK LANJUT (tugas yang harus dikerjakan seseorang).")
        appendLine("- Untuk tindak lanjut, isi PIC dan tenggat hanya bila disebut dalam rapat; jika tidak, tulis \"-\".")
        appendLine("- Catatan notulis bertanda waktu adalah hal yang dianggap penting oleh notulis; pastikan semuanya tercakup.")
        appendLine("- Jangan menyertakan transkrip, penjelasan, atau kalimat pembuka di luar format.")
        appendLine("- Format keluaran: Markdown, persis mengikuti struktur di bawah (tabel memakai tanda |).")
        appendLine()
        appendLine("=== FORMAT ===")
        appendLine("# NOTULEN RAPAT")
        appendLine("| Keterangan | Isi |")
        appendLine("|---|---|")
        appendLine("| Perusahaan | ${company.ifBlank { "-" }} |")
        appendLine("| Judul Rapat | (judul) |")
        appendLine("| Hari/Tanggal | (hari, tanggal) |")
        appendLine("| Waktu | (waktu) |")
        appendLine("| Tempat | (tempat) |")
        appendLine("| Pimpinan Rapat | (jika jelas dari transkrip, selain itu -) |")
        appendLine("| Notulis | (notulis) |")
        appendLine("| Peserta | (daftar peserta) |")
        appendLine()
        appendLine("## 1. Agenda")
        appendLine("1. ...")
        appendLine()
        appendLine("## 2. Ringkasan Rapat")
        appendLine("(satu paragraf, 3–5 kalimat)")
        appendLine()
        appendLine("## 3. Pembahasan")
        appendLine("### 3.1 (Topik)")
        appendLine("- poin pembahasan; sebutkan siapa yang menyampaikan bila jelas")
        appendLine()
        appendLine("## 4. Keputusan")
        appendLine("- ...")
        appendLine()
        appendLine("## 5. Tindak Lanjut")
        appendLine("| No | Tindakan | PIC | Tenggat |")
        appendLine("|---|---|---|---|")
        appendLine("| 1 | ... | ... | ... |")
        appendLine()
        appendLine("## 6. Hal yang Belum Selesai / Perlu Konfirmasi")
        appendLine("- ...")
        appendLine()
        appendLine("## 7. Penutup")
        appendLine("(kalimat penutup singkat, termasuk rencana rapat berikutnya bila disebut)")
        appendLine()
        appendLine("=== DATA RAPAT ===")
        appendLine("Judul: ${m.title.ifBlank { "-" }}")
        appendLine("Hari/Tanggal: ${longDate(m.date, english)}")
        appendLine("Waktu: $waktu")
        appendLine("Durasi rekaman: ${formatDuration(m.durationMs)}")
        appendLine("Tempat: ${m.location.ifBlank { "-" }}")
        appendLine("Notulis: ${notulis.ifBlank { "-" }}")
        appendLine("Peserta (dari notulis): ${m.participants.ifBlank { "- (ambil dari transkrip bila disebut)" }}")
        appendLine("Agenda (dari notulis): ${m.agenda.ifBlank { "- (simpulkan dari transkrip)" }}")
        appendLine()
        appendLine("=== CATATAN NOTULIS (penanda waktu rekaman) ===")
        if (m.marks.isEmpty()) appendLine("(tidak ada)")
        for (mk in m.marks) appendLine("[${formatDuration(mk.atMs)}] ${mk.text}")
        appendLine()
        appendLine("=== TRANSKRIP ===")
        append(transcript)
    }
}
