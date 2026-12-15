package com.geochem.notulenai.core

object Prompts {

    private fun languageRule(lang: MeetingLanguage): String = when (lang) {
        MeetingLanguage.INDONESIAN -> "Rapat berbahasa Indonesia. Tulis apa yang diucapkan apa adanya; istilah asing atau daerah ditulis seperti diucapkan."
        MeetingLanguage.MIXED -> "Rapat memakai campuran Bahasa Indonesia dan Inggris. Tulis setiap kalimat dalam bahasa aslinya, jangan diterjemahkan."
        MeetingLanguage.ENGLISH -> "The meeting is in English. Transcribe it in English as spoken; do not translate."
        MeetingLanguage.LOCAL -> "Rapat mungkin memakai bahasa daerah (Jawa, Sunda, atau lainnya) bercampur Bahasa Indonesia. Tulis dalam bahasa aslinya seperti diucapkan, jangan diterjemahkan."
    }

    fun transcription(
        m: Meeting,
        options: ProcessOptions,
        dictionary: String,
        typeNames: List<String>,
    ): String = buildString {
        appendLine("Anda adalah transkriptor profesional untuk rapat di Indonesia.")
        appendLine("Tugas: buat TRANSKRIP LENGKAP dari rekaman rapat terlampir.")
        appendLine()
        appendLine("Aturan:")
        appendLine("1. ${languageRule(options.language)} Jangan meringkas, jangan menambah komentar.")
        if (options.diarize) {
            appendLine("2. Satu baris per giliran bicara, dengan format:")
            appendLine("   [mm:ss] Nama atau Pembicara N: ucapan")
            appendLine("   Gunakan [jj:mm:ss] bila rekaman lebih dari satu jam.")
            appendLine("3. Bedakan pembicara dari suaranya. Jika nama seseorang disebut atau dipanggil dalam percakapan, gunakan nama itu secara konsisten. Jika tidak diketahui, pakai \"Pembicara 1\", \"Pembicara 2\", dan seterusnya secara konsisten.")
        } else {
            appendLine("2. Satu baris per kalimat atau gagasan, dengan format:")
            appendLine("   [mm:ss] ucapan")
            appendLine("   Gunakan [jj:mm:ss] bila rekaman lebih dari satu jam.")
            appendLine("3. Tidak perlu menyebut nama pembicara.")
        }
        appendLine("4. Kata pengisi yang tidak bermakna (eh, emm) boleh dihilangkan, tetapi jangan mengubah makna.")
        appendLine("5. Bagian yang tidak terdengar jelas ditulis [tidak jelas].")
        appendLine("6. Tulis angka, satuan, tanggal, nilai uang, dan nama tempat setepat mungkin.")
        appendLine()
        appendLine("Konteks rapat:")
        appendLine("- Judul: ${m.title.ifBlank { "-" }}")
        if (typeNames.isNotEmpty()) appendLine("- Jenis rapat: ${typeNames.joinToString(", ")}")
        appendLine("- Peserta yang diketahui: ${m.participants.ifBlank { "-" }}")
        appendLine("- Agenda: ${m.agenda.ifBlank { "-" }}")
        if (dictionary.isNotBlank()) {
            appendLine("- Nama dan istilah yang mungkin muncul (gunakan ejaan ini): $dictionary")
        }
        appendLine()
        append("Keluarkan HANYA transkripnya, tanpa kalimat pembuka atau penutup.")
    }

    private fun styleRule(template: Template, typeNames: List<String>): String = when (template) {
        Template.FORMAL -> "Gaya: notulen resmi yang lengkap dan formal."
        Template.BRIEF -> "Gaya: ringkas. Setiap bagian cukup poin terpenting saja (pembahasan maksimal 3 poin per topik), tetapi keputusan dan tindak lanjut tetap lengkap."
        Template.COMMUNITY -> "Gaya: notulen rapat warga/keluarga/komunitas. Bahasa sederhana, sopan, dan mudah dipahami semua orang; hindari istilah kantor yang kaku."
        Template.AUTO -> buildString {
            append("Gaya: sesuaikan dengan jenis dan isi rapat. Rapat kantor, klien, atau proyek ditulis formal; rapat RT/RW, keluarga, komunitas, atau pribadi ditulis dengan bahasa sederhana dan hangat namun tetap rapi.")
            if (typeNames.isNotEmpty()) append(" Jenis rapat ini: ${typeNames.joinToString(", ")}.")
        }
    }

    fun minutes(
        m: Meeting,
        transcript: String,
        options: ProcessOptions,
        organization: String,
        notulis: String,
        typeNames: List<String>,
    ): String = buildString {
        val english = options.minutesInEnglish
        val end = if (m.durationMs > 0) endTime(m.startTime, m.durationMs) else ""
        val waktu = if (end.isNotEmpty()) "${m.startTime} – $end (perkiraan)" else m.startTime

        appendLine("Anda adalah notulis profesional${if (organization.isNotBlank()) " untuk $organization" else ""}.")
        appendLine("Susun NOTULEN RAPAT (Minutes of Meeting) yang rapi berdasarkan transkrip dan catatan notulis di bawah.")
        appendLine()
        appendLine("Aturan penting:")
        appendLine("- Gunakan HANYA informasi dari transkrip, catatan notulis, dan data rapat. Jangan mengarang nama, angka, tanggal, biaya, atau keputusan. Jika suatu informasi tidak ada, tulis \"-\".")
        appendLine("- ${styleRule(options.template, typeNames)}")
        if (english) {
            appendLine("- Tulis seluruh notulen dalam bahasa Inggris (English). Terjemahkan judul bagian: MINUTES OF MEETING, Agenda, Summary, Discussion, Decisions, Action Items, Open Issues, Closing; kolom tabel: Item/Details, No/Action/PIC/Due Date. Nomor bagian tetap sama.")
        } else {
            appendLine("- Tulis dalam Bahasa Indonesia yang baik dan benar.")
        }
        appendLine("- Setiap topik penting, angka, biaya, lokasi, tenggat, dan kesepakatan harus tercatat.")
        appendLine("- Bedakan dengan jelas KEPUTUSAN (sudah disepakati) dan TINDAK LANJUT (tugas yang harus dikerjakan seseorang).")
        appendLine("- Untuk tindak lanjut, isi PIC dan tenggat hanya bila disebut dalam rapat; jika tidak, tulis \"-\".")
        appendLine("- Bagian 6 berisi hal yang belum jelas, belum disepakati, atau perlu dipastikan lagi.")
        appendLine("- Catatan notulis bertanda waktu adalah hal yang dianggap penting oleh notulis; pastikan semuanya tercakup.")
        appendLine("- Jangan menyertakan transkrip, penjelasan, atau kalimat pembuka di luar format.")
        appendLine("- Format keluaran: Markdown, persis mengikuti struktur dan nomor bagian di bawah (tabel memakai tanda |).")
        appendLine()
        appendLine("=== FORMAT ===")
        appendLine("# NOTULEN RAPAT")
        appendLine("| Keterangan | Isi |")
        appendLine("|---|---|")
        if (organization.isNotBlank()) appendLine("| Organisasi | $organization |")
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
        if (typeNames.isNotEmpty()) appendLine("Jenis rapat: ${typeNames.joinToString(", ")}")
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

    /** Potongan ±30 detik untuk teks langsung saat merekam. Jawaban berupa JSON. */
    fun liveChunk(language: MeetingLanguage, dictionary: String): String = buildString {
        appendLine("Transkripsikan potongan rekaman rapat (±30 detik) terlampir.")
        appendLine(languageRule(language))
        appendLine("Tulis ringkas apa yang diucapkan, tanpa nama pembicara dan tanpa label waktu.")
        if (dictionary.isNotBlank()) appendLine("Ejaan nama dan istilah: $dictionary")
        appendLine("Nilai juga apakah suaranya cukup jelas untuk ditranskrip.")
        appendLine("Jawab HANYA dengan JSON: {\"text\": \"...\", \"clear\": true/false, \"note\": \"alasan singkat bila tidak jelas, mis. terlalu pelan / bising / tidak ada suara\"}")
        append("Jika tidak ada ucapan sama sekali, isi text dengan string kosong dan clear false.")
    }

    /** Uji mikrofon 10 detik sebelum rapat. Jawaban berupa JSON. */
    fun micTest(): String = buildString {
        appendLine("Ini rekaman uji mikrofon 10 detik dari HP yang akan dipakai merekam rapat.")
        appendLine("Tuliskan kalimat yang terdengar, lalu nilai kualitas rekamannya untuk keperluan transkrip.")
        appendLine("Jawab HANYA dengan JSON:")
        appendLine("{\"heard\": \"kalimat yang terdengar, atau string kosong\", \"verdict\": \"jelas\" | \"pelan\" | \"bising\" | \"kosong\", \"advice\": \"satu kalimat saran dalam Bahasa Indonesia\"}")
        append("verdict: jelas = ucapan mudah ditranskrip; pelan = suara terlalu kecil/jauh; bising = banyak suara latar; kosong = tidak ada ucapan.")
    }

    /** Tanya AI: tanya jawab tentang isi satu rapat saja. */
    fun askAboutMeeting(m: Meeting, minutes: String, transcript: String, question: String): String = buildString {
        appendLine("Anda asisten yang menjawab pertanyaan tentang SATU rapat berdasarkan notulen dan transkrip di bawah.")
        appendLine("Aturan:")
        appendLine("- Jawab hanya berdasarkan isi rapat ini. Jika jawabannya tidak ada di rapat, katakan dengan jujur bahwa hal itu tidak dibahas.")
        appendLine("- Jawab dalam bahasa yang sama dengan pertanyaan (umumnya Bahasa Indonesia), singkat dan jelas. Boleh memakai poin.")
        appendLine("- Bila menyebut sesuatu dari transkrip, sertakan label waktunya persis seperti di transkrip, mis. [12:34], supaya pengguna bisa memutar rekamannya.")
        appendLine("- Bila diminta membuat draf (email, pesan, pengumuman), buat drafnya dari isi rapat.")
        appendLine("- Jangan memakai judul Markdown (#). Tebal (**) boleh.")
        appendLine()
        appendLine("=== DATA RAPAT ===")
        appendLine("Judul: ${m.title.ifBlank { "-" }}")
        appendLine("Tanggal: ${longDate(m.date)} ${m.startTime}")
        appendLine("Peserta: ${m.participants.ifBlank { "-" }}")
        appendLine()
        appendLine("=== NOTULEN ===")
        appendLine(minutes.ifBlank { "(belum ada)" })
        appendLine()
        appendLine("=== TRANSKRIP ===")
        appendLine(transcript.ifBlank { "(belum ada)" })
        appendLine()
        appendLine("=== PERTANYAAN ===")
        append(question)
    }
}
