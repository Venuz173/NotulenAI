package com.geochem.notulenai.core

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readUTF8Line
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class GeminiException(message: String, val status: Int = 0) : Exception(message)

/** Audio kecil yang dikirim langsung di dalam permintaan (teks langsung, uji mikrofon). */
class InlineAudio(val bytes: ByteArray, val mimeType: String)

/**
 * Klien Gemini API (REST) memakai Ktor, tanpa SDK tambahan.
 * - Audio panjang diunggah lewat Files API (mendukung rekaman berjam-jam).
 * - Transkrip, notulen, teks langsung, dan Tanya AI memakai generateContent.
 *
 * HttpClient dibuat oleh app (mesin OkHttp di Android), dengan batas waktu yang panjang.
 */
class GeminiClient(
    private val http: HttpClient,
    private val apiKey: String,
    model: String,
) {
    val model = model.trim().removePrefix("models/").ifEmpty { DEFAULT_MODEL }
    private val base = "https://generativelanguage.googleapis.com"
    private val json = Json { ignoreUnknownKeys = true }

    data class UploadedFile(val name: String, val uri: String, val mimeType: String)

    /** Daftar model yang bisa dipakai generateContent. Sekaligus mengetes API key. */
    suspend fun listModels(): List<String> {
        val body = call(HttpMethod.Get, "$base/v1beta/models?pageSize=1000")
        val arr = json.parseToJsonElement(body).jsonObject["models"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el.jsonObject
            val name = o["name"]?.jsonPrimitive?.content?.removePrefix("models/") ?: return@mapNotNull null
            val methods = o["supportedGenerationMethods"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
            val lower = name.lowercase()
            val skip = listOf("tts", "image", "embedding", "live", "robotics", "computer-use", "audio").any { lower.contains(it) }
            if ("generateContent" in methods && lower.startsWith("gemini") && !skip) name else null
        }.sortedDescending()
    }

    /** Unggah file audio (resumable upload) dengan laporan persen. */
    suspend fun uploadFile(
        fs: FileSystem,
        path: Path,
        mime: String,
        displayName: String,
        onProgress: (Int) -> Unit,
    ): UploadedFile {
        val len = fs.metadataOrNull(path)?.size ?: 0L
        if (len <= 0L) throw GeminiException("File rekaman kosong.")

        // 1) Mulai sesi unggah
        val meta = buildJsonObject { putJsonObject("file") { put("display_name", displayName) } }.toString()
        val start = http.request("$base/upload/v1beta/files") {
            method = HttpMethod.Post
            header("x-goog-api-key", apiKey)
            header("X-Goog-Upload-Protocol", "resumable")
            header("X-Goog-Upload-Command", "start")
            header("X-Goog-Upload-Header-Content-Length", len.toString())
            header("X-Goog-Upload-Header-Content-Type", mime)
            setBody(TextContent(meta, ContentType.Application.Json))
        }
        if (start.status.value !in 200..299) throw GeminiException(errorMessage(start.status.value, start.bodyAsText()), start.status.value)
        val uploadUrl = start.headers["X-Goog-Upload-URL"]
            ?: throw GeminiException("Gemini tidak memberikan alamat unggah. Coba lagi.")

        // 2) Kirim isi file sedikit demi sedikit
        val content = object : OutgoingContent.WriteChannelContent() {
            override val contentLength: Long = len
            override val contentType: ContentType = ContentType.parse(mime)
            override suspend fun writeTo(channel: ByteWriteChannel) {
                withContext(Dispatchers.IO) {
                    fs.source(path).buffer().use { src ->
                        val buf = ByteArray(64 * 1024)
                        var sent = 0L
                        var last = -1
                        while (true) {
                            val n = src.read(buf)
                            if (n < 0) break
                            channel.writeFully(buf, 0, n)
                            sent += n
                            val pct = (sent * 100 / len).toInt()
                            if (pct != last) {
                                last = pct
                                onProgress(pct)
                            }
                        }
                        channel.flush()
                    }
                }
            }
        }
        val up = http.request(uploadUrl) {
            method = HttpMethod.Post
            header("X-Goog-Upload-Offset", "0")
            header("X-Goog-Upload-Command", "upload, finalize")
            setBody(content)
        }
        val body = up.bodyAsText()
        if (up.status.value !in 200..299) throw GeminiException(errorMessage(up.status.value, body), up.status.value)
        val f = json.parseToJsonElement(body).jsonObject["file"]?.jsonObject
            ?: throw GeminiException("Jawaban unggah Gemini tidak dikenali.")
        return UploadedFile(
            name = f["name"]!!.jsonPrimitive.content,
            uri = f["uri"]!!.jsonPrimitive.content,
            mimeType = f["mimeType"]?.jsonPrimitive?.content ?: mime,
        )
    }

    /** Tunggu sampai Gemini selesai memproses file (state ACTIVE). */
    suspend fun waitUntilActive(name: String, timeoutMs: Long = 15 * 60_000L) {
        var waited = 0L
        while (waited < timeoutMs) {
            val body = call(HttpMethod.Get, "$base/v1beta/$name")
            when (json.parseToJsonElement(body).jsonObject["state"]?.jsonPrimitive?.content) {
                "ACTIVE" -> return
                "FAILED" -> throw GeminiException("Gemini gagal membaca file audio. Pastikan formatnya didukung (aac, mp3, m4a, wav, ogg, opus, flac).")
            }
            delay(3_000)
            waited += 3_000
        }
        throw GeminiException("Gemini terlalu lama memproses audio. Coba lagi nanti.")
    }

    suspend fun deleteFile(name: String) {
        // Tidak masalah bila gagal: file di Gemini otomatis terhapus setelah 48 jam.
        runCatching { call(HttpMethod.Delete, "$base/v1beta/$name") }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun requestBody(prompt: String, file: UploadedFile?, inline: InlineAudio?, jsonOutput: Boolean): String {
        val parts = buildJsonArray {
            add(buildJsonObject { put("text", prompt) })
            if (file != null) add(buildJsonObject {
                putJsonObject("file_data") {
                    put("mime_type", file.mimeType)
                    put("file_uri", file.uri)
                }
            })
            if (inline != null) add(buildJsonObject {
                putJsonObject("inline_data") {
                    put("mime_type", inline.mimeType)
                    put("data", Base64.encode(inline.bytes))
                }
            })
        }
        return buildJsonObject {
            putJsonArray("contents") {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", parts)
                })
            }
            if (jsonOutput) putJsonObject("generationConfig") { put("responseMimeType", "application/json") }
        }.toString()
    }

    private fun modelFor(modelOverride: String?): String =
        modelOverride?.trim()?.removePrefix("models/")?.ifEmpty { null } ?: model

    /** Prompt (+ audio yang sudah diunggah atau audio kecil) -> teks. */
    suspend fun generate(
        prompt: String,
        file: UploadedFile? = null,
        inline: InlineAudio? = null,
        jsonOutput: Boolean = false,
        modelOverride: String? = null,
        retries: Int = 3,
    ): String {
        val body = requestBody(prompt, file, inline, jsonOutput)
        val url = "$base/v1beta/models/${modelFor(modelOverride)}:generateContent"
        var attempt = 0
        while (true) {
            attempt++
            try {
                return parseText(call(HttpMethod.Post, url, body))
            } catch (e: GeminiException) {
                val retryable = e.status in setOf(500, 502, 503, 504)
                if (!retryable || attempt >= retries) throw e
                delay(15_000L * attempt)
            }
        }
    }

    /**
     * Seperti [generate], tetapi jawaban dibaca sedikit demi sedikit (streaming).
     * [onText] menerima seluruh teks yang sudah masuk sejauh ini, untuk progres dan pratinjau.
     * Data yang terus mengalir juga membuat koneksi lebih jarang diputus di tengah jalan.
     */
    suspend fun generateStream(
        prompt: String,
        file: UploadedFile? = null,
        modelOverride: String? = null,
        retries: Int = 3,
        onText: (String) -> Unit = {},
    ): String {
        val body = requestBody(prompt, file, null, jsonOutput = false)
        val url = "$base/v1beta/models/${modelFor(modelOverride)}:streamGenerateContent?alt=sse"
        var attempt = 0
        while (true) {
            attempt++
            try {
                return streamOnce(url, body, onText)
            } catch (e: GeminiException) {
                val retryable = e.status in setOf(500, 502, 503, 504)
                if (!retryable || attempt >= retries) throw e
                delay(15_000L * attempt)
            }
        }
    }

    private suspend fun streamOnce(url: String, body: String, onText: (String) -> Unit): String {
        val acc = StreamAccumulator()
        http.prepareRequest(url) {
            method = HttpMethod.Post
            header("x-goog-api-key", apiKey)
            setBody(TextContent(body, ContentType.Application.Json))
        }.execute { res ->
            val code = res.status.value
            if (code !in 200..299) throw GeminiException(errorMessage(code, res.bodyAsText()), code)
            val ch = res.bodyAsChannel()
            while (true) {
                val line = ch.readUTF8Line() ?: break
                if (acc.feedLine(line)) onText(acc.text)
            }
        }
        return acc.finish()
    }

    private fun parseText(res: String): String {
        val o = json.parseToJsonElement(res).jsonObject
        val cands = o["candidates"] as? JsonArray
        if (cands.isNullOrEmpty()) {
            val reason = (o["promptFeedback"] as? JsonObject)?.get("blockReason")?.jsonPrimitive?.content.orEmpty()
            throw GeminiException("Gemini tidak memberi jawaban" + (if (reason.isNotEmpty()) " ($reason)." else "."))
        }
        val c = cands[0].jsonObject
        val parts = (c["content"] as? JsonObject)?.get("parts") as? JsonArray
        val sb = StringBuilder()
        parts?.forEach { p ->
            val po = p.jsonObject
            if (po["thought"]?.jsonPrimitive?.booleanOrNull == true) return@forEach
            sb.append(po["text"]?.jsonPrimitive?.content.orEmpty())
        }
        val text = sb.toString().trim()
        val finish = c["finishReason"]?.jsonPrimitive?.content.orEmpty()
        if (text.isEmpty()) {
            throw GeminiException("Jawaban Gemini kosong" + (if (finish.isNotEmpty()) " ($finish)." else ".") + " Coba lagi.")
        }
        return if (finish == "MAX_TOKENS") {
            "$text\n\n[Catatan: hasil terpotong karena melebihi batas panjang jawaban model.]"
        } else text
    }

    private suspend fun call(method: HttpMethod, url: String, body: String? = null): String {
        val res: HttpResponse = http.request(url) {
            this.method = method
            header("x-goog-api-key", apiKey)
            if (body != null) setBody(TextContent(body, ContentType.Application.Json))
        }
        val text = res.bodyAsText()
        val code = res.status.value
        if (code in 200..299) return text
        throw GeminiException(errorMessage(code, text), code)
    }

    private fun errorMessage(code: Int, body: String): String {
        val apiMsg = runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
        }.getOrNull().orEmpty()
        val hint = when (code) {
            400 -> if (apiMsg.contains("API key", ignoreCase = true))
                "API key tidak valid. Periksa kembali di Pengaturan."
            else "Permintaan ditolak Gemini."
            401, 403 -> "API key tidak diizinkan. Periksa API key di Pengaturan."
            404 -> "Model \"$model\" tidak ditemukan. Buka Pengaturan, tekan \"Tes API key & pilih model\"."
            429 -> "Kuota Gemini habis atau terlalu sering dipakai. Tunggu beberapa menit lalu coba lagi."
            500, 502, 503, 504 -> "Server Gemini sedang sibuk. Coba lagi beberapa saat."
            else -> "Gemini mengembalikan galat $code."
        }
        return if (apiMsg.isNotEmpty()) "$hint\n\nDetail: $apiMsg" else hint
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-flash-latest"
        /** Model ringan untuk teks langsung dan uji mikrofon, supaya kuota model utama tidak cepat habis. */
        const val LIVE_MODEL = "gemini-flash-lite-latest"
    }
}

/** Hasil uji mikrofon dari Gemini. */
data class MicTestResult(val heard: String, val verdict: String, val advice: String)

/** Membaca JSON jawaban teks langsung / uji mikrofon dengan toleran. */
object AiJson {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun obj(text: String): JsonObject? = runCatching {
        val t = stripCodeFence(text)
        val start = t.indexOf('{')
        val end = t.lastIndexOf('}')
        json.parseToJsonElement(if (start >= 0 && end > start) t.substring(start, end + 1) else t).jsonObject
    }.getOrNull()

    fun liveChunk(text: String, startMs: Long): LiveChunk {
        val o = obj(text) ?: return LiveChunk(startMs, text.trim(), unclear = false)
        val t = o["text"]?.jsonPrimitive?.content?.trim().orEmpty()
        val clear = o["clear"]?.jsonPrimitive?.booleanOrNull ?: true
        val note = o["note"]?.jsonPrimitive?.content?.trim().orEmpty()
        return LiveChunk(startMs, t, unclear = !clear || t.isEmpty(), note = if (clear && t.isNotEmpty()) "" else note)
    }

    fun micTest(text: String): MicTestResult {
        val o = obj(text) ?: return MicTestResult(text.trim(), "jelas", "")
        return MicTestResult(
            heard = o["heard"]?.jsonPrimitive?.content?.trim().orEmpty(),
            verdict = o["verdict"]?.jsonPrimitive?.content?.trim()?.lowercase().orEmpty().ifEmpty { "jelas" },
            advice = o["advice"]?.jsonPrimitive?.content?.trim().orEmpty(),
        )
    }
}
