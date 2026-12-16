package com.geochem.notulenai

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.geochem.notulenai.core.Dictionary
import com.geochem.notulenai.core.DocKind
import com.geochem.notulenai.core.GeminiClient
import com.geochem.notulenai.core.GeminiException
import com.geochem.notulenai.core.Meeting
import com.geochem.notulenai.core.ProcessOptions
import com.geochem.notulenai.core.ProcessProgress
import com.geochem.notulenai.core.Prompts
import com.geochem.notulenai.core.UploadRef
import com.geochem.notulenai.core.normalizeAudioMime
import com.geochem.notulenai.core.stripCodeFence
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

sealed interface ProcessState {
    /** [progress] = perkiraan progres total 0..1 (null bila belum bisa diperkirakan). */
    data class Running(val step: String, val progress: Float? = null) : ProcessState
    /** [network] = gagal karena koneksi, supaya layar bisa memberi tips baterai. */
    data class Failed(val message: String, val network: Boolean = false) : ProcessState
    data class Done(val message: String) : ProcessState
}

enum class ProcessMode {
    /** Transkrip dari rekaman, lalu notulen. */
    FULL,
    /** Hanya menyusun notulen dari transkrip yang ada. */
    MINUTES_ONLY,
    /** "Coba lagi": lanjutkan dari tahap terakhir yang belum selesai. */
    RESUME,
}

/**
 * Menjalankan proses AI (unggah → transkrip → notulen) di luar layar.
 * Selama berjalan, [ProcessingService] menjaga app tetap hidup dan punya internet
 * walau layar mati atau pengguna pindah aplikasi.
 */
class ProcessingManager(private val app: NotulenApp) {

    val states = MutableStateFlow<Map<String, ProcessState>>(emptyMap())

    /** Transkrip yang sedang masuk (streaming), untuk pratinjau di tab Transkrip. */
    val partials = MutableStateFlow<Map<String, String>>(emptyMap())

    private val lastOptions = mutableMapOf<String, ProcessOptions>()

    private fun set(id: String, s: ProcessState?) {
        states.value = if (s == null) states.value - id else states.value + (id to s)
    }

    private fun setPartial(id: String, text: String?) {
        partials.value = if (text == null) partials.value - id else partials.value + (id to text)
    }

    fun clear(id: String) = set(id, null)

    fun isRunning(id: String) = states.value[id] is ProcessState.Running

    fun anyRunning() = states.value.values.any { it is ProcessState.Running }

    fun start(meetingId: String, options: ProcessOptions, onlyMinutes: Boolean) =
        run(meetingId, options, if (onlyMinutes) ProcessMode.MINUTES_ONLY else ProcessMode.FULL)

    /** Lanjutkan proses yang gagal, dengan pilihan yang sama seperti sebelumnya. */
    fun retry(meetingId: String) {
        val opts = lastOptions[meetingId] ?: app.settings.let {
            ProcessOptions(it.defaultTemplate, it.defaultLanguage, it.diarize, it.minutesInEnglish)
        }
        run(meetingId, opts, ProcessMode.RESUME)
    }

    private fun run(meetingId: String, options: ProcessOptions, mode: ProcessMode) {
        if (isRunning(meetingId)) return
        lastOptions[meetingId] = options
        set(meetingId, ProcessState.Running("Menyiapkan…", 0f))
        ProcessingService.start(app)
        app.appScope.launch {
            val repo = app.repo
            val settings = app.settings
            var title = "Rapat"
            try {
                var meeting = withContext(Dispatchers.IO) { repo.load(meetingId) }
                    ?: throw GeminiException("Data rapat tidak ditemukan.")
                title = meeting.title.ifBlank { "Rapat" }
                meeting = meeting.copy(template = options.template, language = options.language, diarize = options.diarize)
                withContext(Dispatchers.IO) { repo.save(meeting) }

                val client = app.gemini()
                val types = repo.loadTypes()
                val typeNames = meeting.types.mapNotNull { tid -> types.firstOrNull { it.id == tid }?.name }

                val existing = withContext(Dispatchers.IO) { repo.readDoc(meetingId, DocKind.TRANSCRIPT) }
                val needTranscript = when (mode) {
                    ProcessMode.FULL -> true
                    ProcessMode.MINUTES_ONLY -> false
                    ProcessMode.RESUME -> existing.isBlank()
                }

                val transcript: String
                if (!needTranscript) {
                    transcript = existing
                    if (transcript.isBlank()) throw GeminiException("Transkrip belum ada.")
                } else {
                    transcript = transcribe(meetingId, meeting, client, options, typeNames)
                }

                val minutesStart = if (needTranscript) ProcessProgress.TRANSCRIPT_END else 0f
                set(meetingId, ProcessState.Running("Menyusun notulen…", minutesStart))
                val prompt = Prompts.minutes(meeting, transcript, options, settings.organization, settings.notulis, typeNames)
                val minutes = withNetRetry(meetingId, "Menyusun notulen…", minutesStart) {
                    withContext(Dispatchers.IO) {
                        var last = 0L
                        client.generateStream(prompt) { text ->
                            val now = System.currentTimeMillis()
                            if (now - last > 400) {
                                last = now
                                set(meetingId, ProcessState.Running("Menyusun notulen…", ProcessProgress.minutesOverall(text.length, transcript.length, minutesStart)))
                            }
                        }
                    }
                }
                withContext(Dispatchers.IO) {
                    repo.writeDoc(meetingId, DocKind.MINUTES, stripCodeFence(minutes))
                    // Centang tindak lanjut lama tidak berlaku untuk notulen baru
                    repo.load(meetingId)?.let { repo.save(it.copy(doneActions = emptyList())) }
                }
                set(meetingId, ProcessState.Done("Notulen selesai dibuat ✓"))
                notifyResult(meetingId, title, "Notulen selesai dibuat ✓", "Ketuk untuk membuka hasil rapat.")
            } catch (e: CancellationException) {
                set(meetingId, null)
                throw e
            } catch (e: Exception) {
                val network = isNetworkError(e)
                set(meetingId, ProcessState.Failed(friendlyError(e), network))
                notifyResult(meetingId, title, "Proses gagal", "Ketuk untuk membuka rapat lalu tekan \"Coba lagi\".")
            } finally {
                setPartial(meetingId, null)
                app.notifyChanged()
            }
        }
    }

    /** Unggah (atau pakai ulang unggahan sebelumnya) lalu transkrip secara streaming. */
    private suspend fun transcribe(
        meetingId: String,
        meeting: Meeting,
        client: GeminiClient,
        options: ProcessOptions,
        typeNames: List<String>,
    ): String {
        val repo = app.repo
        val audio = repo.audioPath(meeting)
        val size = withContext(Dispatchers.IO) { repo.fs.metadataOrNull(audio)?.size ?: 0L }
        if (size == 0L) throw GeminiException("File rekaman tidak ditemukan atau kosong.")
        val mime = normalizeAudioMime(meeting.audioMime, audio.name)

        // 1) Pakai unggahan sebelumnya bila masih tersimpan di Gemini
        var uploaded: GeminiClient.UploadedFile? = null
        val ref = withContext(Dispatchers.IO) { repo.readUploadRef(meetingId) }
        if (ref != null && ref.usable(System.currentTimeMillis(), size)) {
            set(meetingId, ProcessState.Running("Memeriksa rekaman yang sudah diunggah…", ProcessProgress.UPLOAD_END))
            val candidate = GeminiClient.UploadedFile(ref.name, ref.uri, ref.mimeType)
            uploaded = runCatching {
                withNetRetry(meetingId, "Memeriksa rekaman yang sudah diunggah…", ProcessProgress.UPLOAD_END) {
                    withContext(Dispatchers.IO) { client.waitUntilActive(candidate.name) }
                }
                candidate
            }.getOrElse { e ->
                if (e is CancellationException) throw e
                null
            }
        }

        // 2) Unggah bila belum ada
        if (uploaded == null) {
            val mb = size / 1_048_576.0
            val label = String.format(Locale.US, "Mengunggah rekaman (%.1f MB)…", mb)
            set(meetingId, ProcessState.Running(label, 0f))
            uploaded = withNetRetry(meetingId, label, 0f) {
                withContext(Dispatchers.IO) {
                    client.uploadFile(repo.fs, audio, mime, audio.name) { pct ->
                        set(meetingId, ProcessState.Running(label, ProcessProgress.upload(pct)))
                    }
                }
            }
            withContext(Dispatchers.IO) {
                repo.writeUploadRef(meetingId, UploadRef(uploaded.name, uploaded.uri, uploaded.mimeType, System.currentTimeMillis(), size))
            }
            set(meetingId, ProcessState.Running("Gemini sedang membaca audio…", ProcessProgress.UPLOAD_END))
            withNetRetry(meetingId, "Gemini sedang membaca audio…", ProcessProgress.UPLOAD_END) {
                withContext(Dispatchers.IO) { client.waitUntilActive(uploaded.name) }
            }
        }

        // 3) Transkrip, teks masuk sedikit demi sedikit
        val label = "Mentranskrip rekaman…"
        set(meetingId, ProcessState.Running(label, ProcessProgress.READY_END))
        val dictionary = Dictionary.promptTerms(withContext(Dispatchers.IO) { repo.loadDictionary() })
        val prompt = Prompts.transcription(meeting, options, dictionary, typeNames)
        val file = uploaded
        val text = withNetRetry(meetingId, label, ProcessProgress.READY_END) {
            withContext(Dispatchers.IO) {
                var last = 0L
                client.generateStream(prompt, file = file) { partial ->
                    val now = System.currentTimeMillis()
                    if (now - last > 500) {
                        last = now
                        setPartial(meetingId, partial)
                        set(meetingId, ProcessState.Running(label, ProcessProgress.transcriptOverall(partial, meeting.durationMs)))
                    }
                }
            }
        }
        withContext(Dispatchers.IO) {
            repo.writeDoc(meetingId, DocKind.TRANSCRIPT, stripCodeFence(text))
            client.deleteFile(file.name)
            repo.clearUploadRef(meetingId)
        }
        setPartial(meetingId, null)
        app.notifyChanged()
        return text
    }

    /**
     * Ulangi [block] bila koneksi putus sebentar (maks. 4 kali, jeda 5, 15, 30 detik).
     * Galat lain (API key, kuota, dan sebagainya) langsung diteruskan.
     */
    private suspend fun <T> withNetRetry(id: String, label: String, progress: Float, block: suspend () -> T): T {
        val waits = longArrayOf(5_000, 15_000, 30_000)
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val retryable = isNetworkError(e) || (e is GeminiException && e.status in 500..504)
                if (!retryable || attempt >= waits.size) throw e
                val wait = waits[attempt]
                attempt++
                set(id, ProcessState.Running("Koneksi terputus. Mencoba lagi ($attempt/${waits.size})…", progress))
                delay(wait)
                set(id, ProcessState.Running(label, progress))
            }
        }
    }

    private fun notifyResult(id: String, title: String, headline: String, text: String) {
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33
        ) return
        ProcessingService.createChannel(app)
        val open = Intent(app, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_MEETING + id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(app, id.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(app, ProcessingService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$headline · $title")
            .setContentText(text)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(RESULT_NOTIF_BASE + (id.hashCode() and 0xFFFF), n) }
    }

    companion object {
        private const val RESULT_NOTIF_BASE = 0x20000

        fun isNetworkError(e: Throwable): Boolean =
            e is IOException || e is HttpRequestTimeoutException || (e.cause?.let { it is IOException } == true)
    }
}
