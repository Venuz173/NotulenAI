package com.geochem.notulen

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val EXTRA_ID = "meeting_id"

/** Penanda/catatan cepat yang dibuat notulis saat rekaman berjalan. */
data class Mark(val atMs: Long, val text: String)

data class Meeting(
    val id: String,
    var title: String,
    var date: String,          // yyyy-MM-dd
    var startTime: String,     // HH:mm
    var location: String = "",
    var participants: String = "",
    var agenda: String = "",
    var durationMs: Long = 0,
    var audioFile: String = "",
    var audioMime: String = "",
    val marks: MutableList<Mark> = mutableListOf()
) {
    fun toJson(): JSONObject {
        val arr = JSONArray()
        for (m in marks) arr.put(JSONObject().put("atMs", m.atMs).put("text", m.text))
        return JSONObject()
            .put("id", id)
            .put("title", title)
            .put("date", date)
            .put("startTime", startTime)
            .put("location", location)
            .put("participants", participants)
            .put("agenda", agenda)
            .put("durationMs", durationMs)
            .put("audioFile", audioFile)
            .put("audioMime", audioMime)
            .put("marks", arr)
    }

    companion object {
        fun fromJson(o: JSONObject): Meeting {
            val marks = mutableListOf<Mark>()
            val arr = o.optJSONArray("marks")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    marks.add(Mark(m.optLong("atMs"), m.optString("text")))
                }
            }
            return Meeting(
                id = o.getString("id"),
                title = o.optString("title"),
                date = o.optString("date"),
                startTime = o.optString("startTime"),
                location = o.optString("location"),
                participants = o.optString("participants"),
                agenda = o.optString("agenda"),
                durationMs = o.optLong("durationMs"),
                audioFile = o.optString("audioFile"),
                audioMime = o.optString("audioMime"),
                marks = marks
            )
        }

        /** Membuat rapat baru dengan ID berdasarkan waktu sekarang. */
        fun createNow(): Meeting {
            val now = Date()
            return Meeting(
                id = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(now),
                title = "",
                date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now),
                startTime = SimpleDateFormat("HH:mm", Locale.US).format(now)
            )
        }
    }
}

/** Penyimpanan di memori internal HP: files/meetings/<id>/ */
class MeetingStore(context: Context) {
    private val root = File(context.filesDir, "meetings").apply { mkdirs() }

    fun folder(id: String): File = File(root, id).apply { mkdirs() }

    fun list(): List<Meeting> {
        val dirs = root.listFiles() ?: return emptyList()
        return dirs.filter { it.isDirectory }
            .mapNotNull { load(it.name) }
            .sortedByDescending { it.id }
    }

    fun load(id: String): Meeting? {
        val f = File(File(root, id), "meeting.json")
        if (!f.exists()) return null
        return try {
            Meeting.fromJson(JSONObject(f.readText()))
        } catch (e: Exception) {
            null
        }
    }

    fun save(m: Meeting) {
        File(folder(m.id), "meeting.json").writeText(m.toJson().toString(2))
    }

    fun audio(m: Meeting): File = File(folder(m.id), m.audioFile.ifEmpty { "rekaman.aac" })
    fun transcriptFile(id: String): File = File(folder(id), "transkrip.md")
    fun momFile(id: String): File = File(folder(id), "notulen.md")

    fun delete(id: String) {
        File(root, id).deleteRecursively()
    }
}
