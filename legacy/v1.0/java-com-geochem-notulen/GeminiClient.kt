package com.geochem.notulen

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class GeminiException(message: String) : Exception(message)

/**
 * Klien sederhana untuk Gemini API (REST), tanpa library tambahan.
 * - Audio diunggah lewat Files API (mendukung rekaman berjam-jam).
 * - Transkrip & notulen dibuat dengan generateContent.
 */
class GeminiClient(private val apiKey: String, model: String) {

    private val model = model.trim().removePrefix("models/")
    private val base = "https://generativelanguage.googleapis.com"

    data class UploadedFile(val name: String, val uri: String, val mimeType: String)

    /** Daftar model yang bisa dipakai generateContent. Sekaligus mengetes API key. */
    fun listModels(): List<String> {
        val body = request("GET", "$base/v1beta/models?pageSize=1000", null, 30_000)
        val arr = JSONObject(body).optJSONArray("models") ?: return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val m = arr.getJSONObject(i)
            val name = m.optString("name").removePrefix("models/")
            val methods = m.optJSONArray("supportedGenerationMethods")
            var canGenerate = false
            if (methods != null) {
                for (j in 0 until methods.length()) {
                    if (methods.optString(j) == "generateContent") canGenerate = true
                }
            }
            val lower = name.lowercase()
            val skip = lower.contains("tts") || lower.contains("image") || lower.contains("embedding") ||
                lower.contains("live") || lower.contains("robotics") || lower.contains("computer-use")
            if (canGenerate && lower.startsWith("gemini") && !skip) out.add(name)
        }
        return out.sortedDescending()
    }

    /** Unggah file audio (resumable upload). */
    fun uploadFile(file: File, mime: String, onProgress: (Int) -> Unit): UploadedFile {
        val len = file.length()
        if (len <= 0L) throw GeminiException("File rekaman kosong.")

        // 1) Mulai sesi unggah
        val start = URL("$base/upload/v1beta/files").openConnection() as HttpURLConnection
        try {
            start.requestMethod = "POST"
            start.doOutput = true
            start.connectTimeout = 30_000
            start.readTimeout = 60_000
            start.setRequestProperty("x-goog-api-key", apiKey)
            start.setRequestProperty("X-Goog-Upload-Protocol", "resumable")
            start.setRequestProperty("X-Goog-Upload-Command", "start")
            start.setRequestProperty("X-Goog-Upload-Header-Content-Length", len.toString())
            start.setRequestProperty("X-Goog-Upload-Header-Content-Type", mime)
            start.setRequestProperty("Content-Type", "application/json")
            val meta = JSONObject().put("file", JSONObject().put("display_name", file.name)).toString()
            start.outputStream.use { it.write(meta.toByteArray(Charsets.UTF_8)) }
            val code = start.responseCode
            if (code !in 200..299) throw GeminiException(errorMessage(code, readBody(start, code)))
            val uploadUrl = start.getHeaderField("X-Goog-Upload-URL")
                ?: throw GeminiException("Gemini tidak memberikan alamat unggah. Coba lagi.")

            // 2) Kirim isi file
            val up = URL(uploadUrl).openConnection() as HttpURLConnection
            try {
                up.requestMethod = "POST"
                up.doOutput = true
                up.connectTimeout = 30_000
                up.readTimeout = 300_000
                up.setFixedLengthStreamingMode(len)
                up.setRequestProperty("X-Goog-Upload-Offset", "0")
                up.setRequestProperty("X-Goog-Upload-Command", "upload, finalize")
                FileInputStream(file).use { input ->
                    up.outputStream.use { out ->
                        val buf = ByteArray(64 * 1024)
                        var sent = 0L
                        var last = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            sent += n
                            val pct = (sent * 100 / len).toInt()
                            if (pct != last) {
                                last = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
                val code2 = up.responseCode
                val body = readBody(up, code2)
                if (code2 !in 200..299) throw GeminiException(errorMessage(code2, body))
                val f = JSONObject(body).getJSONObject("file")
                return UploadedFile(f.getString("name"), f.getString("uri"), f.optString("mimeType", mime))
            } finally {
                up.disconnect()
            }
        } finally {
            start.disconnect()
        }
    }

    /** Tunggu sampai Gemini selesai memproses file (state ACTIVE). */
    fun waitUntilActive(name: String, timeoutMs: Long = 15 * 60_000L) {
        val until = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < until) {
            val body = request("GET", "$base/v1beta/$name", null, 30_000)
            when (JSONObject(body).optString("state")) {
                "ACTIVE" -> return
                "FAILED" -> throw GeminiException("Gemini gagal membaca file audio. Pastikan formatnya didukung (aac, mp3, m4a, wav, ogg, opus, flac).")
            }
            Thread.sleep(3_000)
        }
        throw GeminiException("Gemini terlalu lama memproses audio. Coba lagi nanti.")
    }

    fun deleteFile(name: String) {
        try {
            request("DELETE", "$base/v1beta/$name", null, 30_000)
        } catch (e: Exception) {
            // Tidak masalah: file di Gemini otomatis terhapus setelah 48 jam.
        }
    }

    /** Prompt + audio -> teks. */
    fun generateWithFile(prompt: String, file: UploadedFile): String {
        val parts = JSONArray()
            .put(JSONObject().put("text", prompt))
            .put(JSONObject().put("file_data", JSONObject().put("mime_type", file.mimeType).put("file_uri", file.uri)))
        return generate(parts)
    }

    /** Prompt teks -> teks. */
    fun generateText(prompt: String): String {
        return generate(JSONArray().put(JSONObject().put("text", prompt)))
    }

    private fun generate(parts: JSONArray): String {
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .toString()
        val url = "$base/v1beta/models/$model:generateContent"

        var attempt = 0
        while (true) {
            attempt++
            try {
                val res = request("POST", url, body, 20 * 60_000)
                return parseText(res)
            } catch (e: RetryableException) {
                if (attempt >= 3) throw GeminiException(e.message ?: "Server Gemini sedang sibuk.")
                Thread.sleep(15_000L * attempt)
            }
        }
    }

    private fun parseText(res: String): String {
        val o = JSONObject(res)
        val cands = o.optJSONArray("candidates")
        if (cands == null || cands.length() == 0) {
            val reason = o.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            throw GeminiException("Gemini tidak memberi jawaban" + (if (reason.isNotEmpty()) " ($reason)." else "."))
        }
        val c = cands.getJSONObject(0)
        val parts = c.optJSONObject("content")?.optJSONArray("parts")
        val sb = StringBuilder()
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val p = parts.getJSONObject(i)
                if (p.optBoolean("thought", false)) continue
                sb.append(p.optString("text"))
            }
        }
        val text = sb.toString().trim()
        val finish = c.optString("finishReason")
        if (text.isEmpty()) {
            throw GeminiException("Jawaban Gemini kosong" + (if (finish.isNotEmpty()) " ($finish)." else ".") + " Coba lagi.")
        }
        return if (finish == "MAX_TOKENS") {
            "$text\n\n[Catatan: hasil terpotong karena melebihi batas panjang jawaban model.]"
        } else text
    }

    private class RetryableException(message: String) : IOException(message)

    private fun request(method: String, url: String, body: String?, readTimeoutMs: Int): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 30_000
            c.readTimeout = readTimeoutMs
            c.setRequestProperty("x-goog-api-key", apiKey)
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val text = readBody(c, code)
            if (code in 200..299) return text
            val msg = errorMessage(code, text)
            if (code == 500 || code == 502 || code == 503 || code == 504) throw RetryableException(msg)
            throw GeminiException(msg)
        } finally {
            c.disconnect()
        }
    }

    private fun readBody(c: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
    }

    private fun errorMessage(code: Int, body: String): String {
        val apiMsg = try {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        } catch (e: Exception) {
            ""
        }
        val hint = when (code) {
            400 -> if (apiMsg.contains("API key", ignoreCase = true))
                "API key tidak valid. Periksa kembali di Pengaturan."
            else "Permintaan ditolak Gemini."
            401, 403 -> "API key tidak diizinkan. Periksa API key di Pengaturan."
            404 -> "Model \"$model\" tidak ditemukan. Buka Pengaturan, tekan 'Tes API key & pilih model'."
            429 -> "Kuota Gemini habis atau terlalu sering dipakai. Tunggu beberapa menit lalu coba lagi."
            500, 502, 503, 504 -> "Server Gemini sedang sibuk. Coba lagi beberapa saat."
            else -> "Gemini mengembalikan galat $code."
        }
        return if (apiMsg.isNotEmpty()) "$hint\n\nDetail: $apiMsg" else hint
    }
}
