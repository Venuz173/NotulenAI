package com.geochem.notulenai.core

/**
 * Kamus ejaan pribadi. Kamus keyboard (Gboard dll.) tidak bisa dibaca app lain,
 * jadi Notulen AI belajar sendiri: dari koreksi pengguna, nama peserta, kontak yang dipilih,
 * dan isian manual. Semua tersimpan hanya di HP dan dikirim ke AI sebagai daftar istilah.
 */
object Dictionary {

    /** Contoh istilah survei (dulu bawaan v1.0), bisa dimuat dari layar Kamus ejaan. */
    val SURVEY_SAMPLE = listOf(
        "geolistrik", "resistivitas", "Schlumberger", "Wenner", "dipole-dipole", "VES", "batimetri",
        "echosounder", "sub-bottom profiler", "pasang surut", "topografi", "GPS RTK", "total station",
        "CPTu", "sondir", "BAST", "SPK", "RAB", "termin",
    )

    fun add(entries: List<DictionaryEntry>, term: String, source: DictSource, wrong: String = ""): List<DictionaryEntry> {
        val t = term.trim()
        if (t.isEmpty()) return entries
        val idx = entries.indexOfFirst { it.term.equals(t, ignoreCase = true) }
        return if (idx >= 0) {
            val e = entries[idx]
            entries.toMutableList().also {
                it[idx] = e.copy(
                    term = t,
                    count = e.count + 1,
                    wrong = wrong.ifBlank { e.wrong },
                    // Sumber manual/koreksi lebih penting daripada peserta
                    source = if (e.source == DictSource.PARTICIPANT) source else e.source,
                )
            }
        } else {
            entries + DictionaryEntry(t, source, 1, wrong.trim())
        }
    }

    fun remove(entries: List<DictionaryEntry>, term: String) = entries.filterNot { it.term.equals(term, ignoreCase = true) }

    /** Catat nama peserta rapat: masuk kamus dan jadi saran "Sering ikut". */
    fun rememberParticipants(entries: List<DictionaryEntry>, names: List<String>): List<DictionaryEntry> {
        var out = entries
        for (n in names) {
            val clean = n.trim()
            if (clean.length in 2..60) out = add(out, clean, DictSource.PARTICIPANT)
        }
        return out
    }

    /** Nama yang paling sering ikut rapat, kecuali yang sudah diisi. */
    fun frequentParticipants(entries: List<DictionaryEntry>, exclude: List<String>, limit: Int = 8): List<String> {
        val ex = exclude.map { it.lowercase() }.toSet()
        return entries.filter { it.source == DictSource.PARTICIPANT || it.source == DictSource.CONTACT }
            .filter { it.term.lowercase() !in ex }
            .sortedByDescending { it.count }
            .take(limit)
            .map { it.term }
    }

    /** Daftar istilah untuk prompt AI, yang paling sering dipakai lebih dulu. */
    fun promptTerms(entries: List<DictionaryEntry>, limit: Int = 200): String =
        entries.sortedByDescending { it.count }.take(limit).joinToString(", ") { e ->
            if (e.wrong.isNotBlank()) "${e.term} (bukan \"${e.wrong}\")" else e.term
        }

    data class Correction(val wrong: String, val right: String)

    private fun tokens(s: String) = s.split(Regex("\\s+")).filter { it.isNotEmpty() }

    private fun trimPunct(s: String) = s.trim { !it.isLetterOrDigit() }

    /**
     * Deteksi satu koreksi kecil antara teks sebelum dan sesudah diedit
     * (mis. "Slumberjer" -> "Schlumberger"). Hanya menawarkan bila perubahannya
     * di satu tempat dan pendek (maks. 4 kata), supaya tidak mengganggu.
     */
    fun detectCorrection(before: String, after: String): Correction? {
        if (before == after) return null
        val a = tokens(before)
        val b = tokens(after)
        var p = 0
        while (p < a.size && p < b.size && a[p] == b[p]) p++
        var sa = a.size
        var sb = b.size
        while (sa > p && sb > p && a[sa - 1] == b[sb - 1]) {
            sa--; sb--
        }
        val wrongTokens = a.subList(p, sa)
        val rightTokens = b.subList(p, sb)
        if (wrongTokens.isEmpty() || rightTokens.isEmpty()) return null
        if (wrongTokens.size > 4 || rightTokens.size > 4) return null
        val wrong = trimPunct(wrongTokens.joinToString(" "))
        val right = trimPunct(rightTokens.joinToString(" "))
        if (right.length < 2 || right.length > 40 || wrong.isEmpty()) return null
        if (wrong.equals(right, ignoreCase = true)) return null
        if (right.none { it.isLetter() }) return null
        // Abaikan perubahan yang hanya menambah/menghapus huruf di akhir kata yang sedang diketik
        if (right.startsWith(wrong) || wrong.startsWith(right)) return null
        return Correction(wrong, right)
    }
}
