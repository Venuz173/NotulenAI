package com.geochem.notulenai

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import com.geochem.notulenai.core.Meeting
import com.geochem.notulenai.core.extensionForMime
import com.geochem.notulenai.core.normalizeAudioMime
import com.geochem.notulenai.core.nowStamp
import java.io.File

/** Memasukkan file audio dari luar (Impor, Bagikan, Buka dengan) sebagai rapat baru. */
object AudioImport {

    private val audioExt = setOf("m4a", "mp3", "aac", "wav", "ogg", "oga", "opus", "flac", "amr", "3gp", "mp4", "weba", "webm", "wma")

    /** URI audio yang dikirim lewat menu Bagikan atau Buka dengan. Kosong bila bukan intent audio. */
    fun urisFrom(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            )
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.let { cd -> (0 until cd.itemCount).mapNotNull { cd.getItemAt(it).uri } }
                ?: emptyList()
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            else -> emptyList()
        }
        return uris.distinct()
    }

    private fun displayName(ctx: Context, uri: Uri): String {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "audio"
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { name = it }
            }
        }
        return name
    }

    /** Apakah file ini audio (dari jenis file atau ekstensinya). */
    fun isAudio(ctx: Context, uri: Uri): Boolean {
        val type = runCatching { ctx.contentResolver.getType(uri) }.getOrNull().orEmpty()
        if (type.startsWith("audio/")) return true
        val ext = displayName(ctx, uri).substringAfterLast('.', "").lowercase()
        return ext in audioExt
    }

    /** Salin file ke penyimpanan app dan buat rapat baru. Mengembalikan id rapat. */
    fun import(ctx: Context, uri: Uri): String {
        val app = NotulenApp.instance
        val name = displayName(ctx, uri)
        val type = runCatching { ctx.contentResolver.getType(uri) }.getOrNull().orEmpty()
        val mime = normalizeAudioMime(type, name)
        var ext = name.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty() || ext.length > 5) ext = extensionForMime(mime)

        val now = nowStamp()
        // Beberapa file bisa diimpor dalam detik yang sama: pastikan id tidak bentrok
        var id = now.id
        var n = 2
        while (app.repo.load(id) != null) id = "${now.id}_${n++}"

        var m = Meeting(
            id = id, date = now.date, startTime = now.time,
            title = name.substringBeforeLast('.').ifBlank { "Rapat impor" },
            audioFile = "rekaman.$ext", audioMime = mime,
        )
        val dest = File(app.repo.audioPath(m).toString())
        val input = ctx.contentResolver.openInputStream(uri) ?: throw IllegalStateException("File tidak bisa dibuka")
        input.use { inp -> dest.outputStream().use { out -> inp.copyTo(out, 256 * 1024) } }
        if (dest.length() == 0L) {
            dest.delete()
            throw IllegalStateException("File kosong")
        }
        runCatching {
            val r = MediaMetadataRetriever()
            r.setDataSource(dest.absolutePath)
            m = m.copy(durationMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L)
            r.release()
        }
        app.repo.save(m)
        return m.id
    }
}
