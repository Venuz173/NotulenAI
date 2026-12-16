package com.geochem.notulenai.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path

enum class DocKind(val fileName: String) {
    TRANSCRIPT("transkrip.md"),
    MINUTES("notulen.md"),
    LIVE("teks-langsung.json"),
}

/**
 * Penyimpanan di memori internal HP: <root>/meetings/<id>/
 * Jenis rapat dan kamus ejaan di <root>/types.json dan <root>/dictionary.json.
 * Lokasi root diberikan oleh app (Android: filesDir).
 */
class MeetingRepository(val fs: FileSystem, val root: Path) {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val meetingsDir = root / "meetings"

    init {
        fs.createDirectories(meetingsDir)
    }

    fun folder(id: String): Path = (meetingsDir / id).also { fs.createDirectories(it) }

    fun list(): List<Meeting> {
        if (!fs.exists(meetingsDir)) return emptyList()
        return fs.list(meetingsDir)
            .filter { fs.metadataOrNull(it)?.isDirectory == true }
            .mapNotNull { load(it.name) }
            .sortedByDescending { it.id }
    }

    fun load(id: String): Meeting? {
        val f = meetingsDir / id / "meeting.json"
        if (!fs.exists(f)) return null
        return runCatching { json.decodeFromString(Meeting.serializer(), fs.read(f) { readUtf8() }) }.getOrNull()
    }

    fun save(m: Meeting) {
        val f = folder(m.id) / "meeting.json"
        writeAtomic(f, json.encodeToString(Meeting.serializer(), m))
    }

    fun audioPath(m: Meeting): Path = folder(m.id) / m.audioFile.ifEmpty { "rekaman.aac" }

    fun docPath(id: String, kind: DocKind): Path = folder(id) / kind.fileName

    fun hasDoc(id: String, kind: DocKind): Boolean {
        val p = meetingsDir / id / kind.fileName
        return fs.exists(p) && (fs.metadataOrNull(p)?.size ?: 0L) > 0L
    }

    fun readDoc(id: String, kind: DocKind): String {
        val p = meetingsDir / id / kind.fileName
        return if (fs.exists(p)) fs.read(p) { readUtf8() } else ""
    }

    fun writeDoc(id: String, kind: DocKind, text: String) = writeAtomic(docPath(id, kind), text)

    /** Level suara per 100 ms (0–255) untuk gambar gelombang di pemutar. */
    fun levelsPath(id: String): Path = folder(id) / "levels.bin"

    fun readLevels(id: String): ByteArray? {
        val p = meetingsDir / id / "levels.bin"
        return if (fs.exists(p)) fs.read(p) { readByteArray() } else null
    }

    fun writeLevels(id: String, levels: ByteArray) {
        fs.write(levelsPath(id)) { write(levels) }
    }

    fun readLive(id: String): List<LiveChunk> {
        val t = readDoc(id, DocKind.LIVE)
        if (t.isBlank()) return emptyList()
        return runCatching { json.decodeFromString(ListSerializer(LiveChunk.serializer()), t) }.getOrDefault(emptyList())
    }

    fun writeLive(id: String, chunks: List<LiveChunk>) =
        writeDoc(id, DocKind.LIVE, json.encodeToString(ListSerializer(LiveChunk.serializer()), chunks))

    fun delete(id: String) {
        fs.deleteRecursively(meetingsDir / id)
    }

    // ---------- Jenis rapat ----------

    private val typesFile = root / "types.json"

    fun loadTypes(): List<MeetingType> {
        if (!fs.exists(typesFile)) return MeetingTypes.defaults
        return runCatching {
            json.decodeFromString(ListSerializer(MeetingType.serializer()), fs.read(typesFile) { readUtf8() })
        }.getOrDefault(MeetingTypes.defaults)
    }

    fun saveTypes(types: List<MeetingType>) =
        writeAtomic(typesFile, json.encodeToString(ListSerializer(MeetingType.serializer()), types))

    /** Hapus jenis: rapatnya tetap ada, hanya labelnya dilepas. */
    fun deleteType(typeId: String) {
        saveTypes(loadTypes().filterNot { it.id == typeId })
        for (m in list()) if (typeId in m.types) save(m.copy(types = m.types - typeId))
    }

    // ---------- Kamus ejaan ----------

    private val dictFile = root / "dictionary.json"

    fun loadDictionary(): List<DictionaryEntry> {
        if (!fs.exists(dictFile)) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(DictionaryEntry.serializer()), fs.read(dictFile) { readUtf8() })
        }.getOrDefault(emptyList())
    }

    fun saveDictionary(entries: List<DictionaryEntry>) =
        writeAtomic(dictFile, json.encodeToString(ListSerializer(DictionaryEntry.serializer()), entries))

    // --- File audio yang sudah diunggah ke Gemini (dipakai ulang saat "Coba lagi") ---

    private fun uploadRefPath(id: String): Path = folder(id) / "gemini_upload.json"

    fun readUploadRef(id: String): UploadRef? {
        val p = uploadRefPath(id)
        if (!fs.exists(p)) return null
        return runCatching { json.decodeFromString(UploadRef.serializer(), fs.read(p) { readUtf8() }) }.getOrNull()
    }

    fun writeUploadRef(id: String, ref: UploadRef) = writeAtomic(uploadRefPath(id), json.encodeToString(UploadRef.serializer(), ref))

    fun clearUploadRef(id: String) {
        runCatching { fs.delete(uploadRefPath(id)) }
    }

    private fun writeAtomic(target: Path, text: String) {
        val parent = target.parent
        if (parent != null) fs.createDirectories(parent)
        val tmp = target.parent!! / (target.name + ".tmp")
        fs.write(tmp) { writeUtf8(text) }
        fs.atomicMove(tmp, target)
    }
}
