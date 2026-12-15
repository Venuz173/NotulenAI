package com.geochem.notulenai

import com.geochem.notulenai.core.Dictionary
import com.geochem.notulenai.core.DocKind
import com.geochem.notulenai.core.GeminiException
import com.geochem.notulenai.core.ProcessOptions
import com.geochem.notulenai.core.Prompts
import com.geochem.notulenai.core.normalizeAudioMime
import com.geochem.notulenai.core.stripCodeFence
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

sealed interface ProcessState {
    data class Running(val step: String, val progress: Float? = null) : ProcessState
    data class Failed(val message: String) : ProcessState
    data class Done(val message: String) : ProcessState
}

/**
 * Menjalankan proses AI (unggah → transkrip → notulen) di luar layar,
 * supaya tetap jalan walau pengguna pindah layar.
 */
class ProcessingManager(private val app: NotulenApp) {

    val states = MutableStateFlow<Map<String, ProcessState>>(emptyMap())

    private fun set(id: String, s: ProcessState?) {
        states.value = if (s == null) states.value - id else states.value + (id to s)
    }

    fun clear(id: String) = set(id, null)

    fun isRunning(id: String) = states.value[id] is ProcessState.Running

    fun start(meetingId: String, options: ProcessOptions, onlyMinutes: Boolean) {
        if (isRunning(meetingId)) return
        set(meetingId, ProcessState.Running("Menyiapkan…"))
        app.appScope.launch {
            val repo = app.repo
            val settings = app.settings
            try {
                var meeting = withContext(Dispatchers.IO) { repo.load(meetingId) }
                    ?: throw GeminiException("Data rapat tidak ditemukan.")
                meeting = meeting.copy(template = options.template, language = options.language, diarize = options.diarize)
                withContext(Dispatchers.IO) { repo.save(meeting) }

                val client = app.gemini()
                val types = repo.loadTypes()
                val typeNames = meeting.types.mapNotNull { id -> types.firstOrNull { it.id == id }?.name }
                val dictionary = Dictionary.promptTerms(withContext(Dispatchers.IO) { repo.loadDictionary() })

                val transcript: String
                if (onlyMinutes) {
                    transcript = withContext(Dispatchers.IO) { repo.readDoc(meetingId, DocKind.TRANSCRIPT) }
                    if (transcript.isBlank()) throw GeminiException("Transkrip belum ada.")
                } else {
                    val audio = repo.audioPath(meeting)
                    val size = withContext(Dispatchers.IO) { repo.fs.metadataOrNull(audio)?.size ?: 0L }
                    if (size == 0L) throw GeminiException("File rekaman tidak ditemukan atau kosong.")
                    val mb = size / 1_048_576.0
                    set(meetingId, ProcessState.Running(String.format(Locale.US, "Mengunggah rekaman (%.1f MB)…", mb), 0f))
                    val mime = normalizeAudioMime(meeting.audioMime, audio.name)
                    val uploaded = withContext(Dispatchers.IO) {
                        client.uploadFile(repo.fs, audio, mime, audio.name) { pct ->
                            set(meetingId, ProcessState.Running("Mengunggah rekaman… $pct%", pct / 100f))
                        }
                    }
                    set(meetingId, ProcessState.Running("Gemini sedang membaca audio…"))
                    withContext(Dispatchers.IO) { client.waitUntilActive(uploaded.name) }
                    set(meetingId, ProcessState.Running("Mentranskrip rekaman… Rapat panjang bisa beberapa menit. Jangan tutup aplikasi."))
                    transcript = withContext(Dispatchers.IO) {
                        client.generate(Prompts.transcription(meeting, options, dictionary, typeNames), file = uploaded)
                    }
                    withContext(Dispatchers.IO) {
                        repo.writeDoc(meetingId, DocKind.TRANSCRIPT, stripCodeFence(transcript))
                        client.deleteFile(uploaded.name)
                    }
                    app.notifyChanged()
                }

                set(meetingId, ProcessState.Running("Menyusun notulen…"))
                val minutes = withContext(Dispatchers.IO) {
                    client.generate(
                        Prompts.minutes(meeting, transcript, options, settings.organization, settings.notulis, typeNames)
                    )
                }
                withContext(Dispatchers.IO) {
                    repo.writeDoc(meetingId, DocKind.MINUTES, stripCodeFence(minutes))
                    // Centang tindak lanjut lama tidak berlaku untuk notulen baru
                    repo.load(meetingId)?.let { repo.save(it.copy(doneActions = emptyList())) }
                }
                set(meetingId, ProcessState.Done("Notulen selesai dibuat ✓"))
            } catch (e: CancellationException) {
                set(meetingId, null)
                throw e
            } catch (e: Exception) {
                set(meetingId, ProcessState.Failed(friendlyError(e)))
            } finally {
                app.notifyChanged()
            }
        }
    }
}
