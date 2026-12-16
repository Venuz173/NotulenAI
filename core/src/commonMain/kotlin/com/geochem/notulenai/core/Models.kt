package com.geochem.notulenai.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Penanda/catatan cepat yang dibuat notulis saat rekaman berjalan. */
@Serializable
data class Mark(val atMs: Long, val text: String)

@Serializable
data class Meeting(
    val id: String,
    val title: String = "",
    val date: String = "",          // yyyy-MM-dd
    val startTime: String = "",     // HH:mm
    val location: String = "",
    val participants: String = "",
    val agenda: String = "",
    val durationMs: Long = 0,
    val audioFile: String = "",
    val audioMime: String = "",
    val marks: List<Mark> = emptyList(),
    /** ID jenis rapat. Satu rapat boleh punya beberapa jenis. */
    val types: List<String> = emptyList(),
    /** Nomor urut tindak lanjut yang sudah dicentang di tab Ringkasan. */
    val doneActions: List<Int> = emptyList(),
    val template: Template = Template.AUTO,
    val language: MeetingLanguage = MeetingLanguage.INDONESIAN,
    val diarize: Boolean = true,
) {
    val participantList: List<String>
        get() = splitNames(participants)

    companion object {
        fun splitNames(s: String): List<String> =
            s.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
}

/** Jenis rapat buatan pengguna (Kantor, RT/RW, Keluarga, ...). */
@Serializable
data class MeetingType(val id: String, val name: String, val color: Int)

object MeetingTypes {
    /** 8 pilihan warna (indeks dipakai oleh app untuk memilih warna). */
    const val COLOR_COUNT = 8

    val defaults = listOf(
        MeetingType("kantor", "Kantor", 0),
        MeetingType("klien", "Klien", 1),
        MeetingType("proyek", "Proyek", 2),
        MeetingType("rtrw", "RT/RW", 3),
        MeetingType("keluarga", "Keluarga", 4),
        MeetingType("pribadi", "Pribadi", 5),
    )

    fun newId(name: String, existing: Collection<MeetingType>): String {
        val base = name.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "jenis" }.take(20)
        var id = base
        var n = 2
        while (existing.any { it.id == id }) id = base + n++
        return id
    }
}

@Serializable
enum class Template(val label: String, val description: String) {
    @SerialName("auto") AUTO("Otomatis", "AI memilih gaya sesuai jenis dan isi rapat"),
    @SerialName("formal") FORMAL("Notulen resmi", "Lengkap dan formal, untuk kantor dan klien"),
    @SerialName("brief") BRIEF("Ringkas", "Poin penting saja, cepat dibaca"),
    @SerialName("community") COMMUNITY("Rapat warga", "Bahasa sederhana untuk RT/RW, keluarga, komunitas"),
}

@Serializable
enum class MeetingLanguage(val label: String) {
    @SerialName("id") INDONESIAN("Indonesia"),
    @SerialName("mixed") MIXED("Campur Indonesia–Inggris"),
    @SerialName("en") ENGLISH("English"),
    @SerialName("local") LOCAL("Jawa / Sunda / daerah"),
}

/** Pilihan saat menekan "Proses dengan AI". */
data class ProcessOptions(
    val template: Template = Template.AUTO,
    val language: MeetingLanguage = MeetingLanguage.INDONESIAN,
    val diarize: Boolean = true,
    val minutesInEnglish: Boolean = false,
)

@Serializable
enum class DictSource {
    @SerialName("manual") MANUAL,
    @SerialName("correction") CORRECTION,
    @SerialName("participant") PARTICIPANT,
    @SerialName("contact") CONTACT,
}

/** Satu istilah atau nama di kamus ejaan pengguna. */
@Serializable
data class DictionaryEntry(
    val term: String,
    val source: DictSource = DictSource.MANUAL,
    /** Berapa kali dipakai (mis. berapa rapat diikuti peserta ini). */
    val count: Int = 1,
    /** Ejaan salah yang pernah dikoreksi pengguna, bila ada. */
    val wrong: String = "",
)

/** Satu potongan teks langsung saat merekam. */
@Serializable
data class LiveChunk(val startMs: Long, val text: String, val unclear: Boolean = false, val note: String = "")

/**
 * Rekaman yang sudah diunggah ke Gemini Files API. Gemini menyimpan file 48 jam,
 * jadi bila proses gagal di tengah jalan, rekaman tidak perlu diunggah ulang.
 */
@Serializable
data class UploadRef(
    val name: String,
    val uri: String,
    val mimeType: String,
    val uploadedAtMs: Long,
    val sizeBytes: Long,
) {
    /** Masih bisa dipakai bila umurnya di bawah 46 jam dan ukuran rekaman tidak berubah. */
    fun usable(nowMs: Long, currentSize: Long): Boolean =
        currentSize == sizeBytes && nowMs - uploadedAtMs in 0 until 46L * 3600_000L
}
