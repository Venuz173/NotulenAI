package com.geochem.notulenai

import android.app.Application
import android.content.Context
import com.geochem.notulenai.core.GeminiClient
import com.geochem.notulenai.core.GeminiException
import com.geochem.notulenai.core.MeetingRepository
import com.geochem.notulenai.core.MeetingLanguage
import com.geochem.notulenai.core.Template
import com.geochem.notulenai.update.UpdateManager
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class NotulenApp : Application() {

    lateinit var repo: MeetingRepository
        private set
    lateinit var settings: Settings
        private set
    lateinit var processing: ProcessingManager
        private set
    lateinit var updates: UpdateManager
        private set

    /** Lingkup untuk pekerjaan yang harus tetap jalan walau layar ditutup (mis. proses AI). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Naik setiap data rapat berubah, supaya layar memuat ulang. */
    val dataVersion = MutableStateFlow(0)
    fun notifyChanged() {
        dataVersion.value++
    }

    val http: HttpClient by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                // Transkrip rapat panjang bisa makan waktu belasan menit
                requestTimeoutMillis = 30 * 60_000L
                socketTimeoutMillis = 25 * 60_000L
                connectTimeoutMillis = 30_000L
            }
        }
    }

    fun gemini(model: String = settings.model): GeminiClient = GeminiClient(http, settings.apiKey, model)

    override fun onCreate() {
        super.onCreate()
        instance = this
        repo = MeetingRepository(FileSystem.SYSTEM, filesDir.toOkioPath())
        settings = Settings(this)
        processing = ProcessingManager(this)
        updates = UpdateManager(this)
    }

    companion object {
        lateinit var instance: NotulenApp
            private set
    }
}

/** Pengaturan pengguna, disimpan di HP. */
class Settings(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Tampilan Glass (true) atau Polos (false); diamati oleh tema. */
    val glass = MutableStateFlow(sp.getBoolean("glass", true))

    var apiKey: String
        get() = (sp.getString("api_key", "") ?: "").trim()
        set(v) = sp.edit().putString("api_key", v.trim()).apply()

    var model: String
        get() = (sp.getString("model", GeminiClient.DEFAULT_MODEL) ?: "").trim().removePrefix("models/")
            .ifEmpty { GeminiClient.DEFAULT_MODEL }
        set(v) = sp.edit().putString("model", v.trim().removePrefix("models/")).apply()

    var organization: String
        get() = sp.getString("organization", "") ?: ""
        set(v) = sp.edit().putString("organization", v.trim()).apply()

    var notulis: String
        get() = sp.getString("notulis", "") ?: ""
        set(v) = sp.edit().putString("notulis", v.trim()).apply()

    var minutesInEnglish: Boolean
        get() = sp.getBoolean("english", false)
        set(v) = sp.edit().putBoolean("english", v).apply()

    var liveText: Boolean
        get() = sp.getBoolean("live_text", true)
        set(v) = sp.edit().putBoolean("live_text", v).apply()

    var autoUpdate: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit().putBoolean("auto_update", v).apply()

    var lastUpdateCheck: Long
        get() = sp.getLong("last_update_check", 0L)
        set(v) = sp.edit().putLong("last_update_check", v).apply()

    var defaultTemplate: Template
        get() = runCatching { Template.valueOf(sp.getString("template", "") ?: "") }.getOrDefault(Template.AUTO)
        set(v) = sp.edit().putString("template", v.name).apply()

    var defaultLanguage: MeetingLanguage
        get() = runCatching { MeetingLanguage.valueOf(sp.getString("language", "") ?: "") }.getOrDefault(MeetingLanguage.INDONESIAN)
        set(v) = sp.edit().putString("language", v.name).apply()

    var diarize: Boolean
        get() = sp.getBoolean("diarize", true)
        set(v) = sp.edit().putBoolean("diarize", v).apply()

    fun setGlass(v: Boolean) {
        sp.edit().putBoolean("glass", v).apply()
        glass.value = v
    }
}

/** Pesan galat yang mudah dipahami. */
fun friendlyError(e: Throwable): String = when (e) {
    is UnknownHostException, is ConnectException -> "Tidak bisa terhubung ke internet. Periksa Wi-Fi/data seluler lalu tekan \"Coba lagi\"."
    is SocketTimeoutException, is HttpRequestTimeoutException -> "Waktu habis menunggu jawaban. Coba lagi dengan sinyal yang lebih stabil."
    is java.io.IOException -> "Koneksi internet terputus di tengah proses. Tekan \"Coba lagi\" untuk melanjutkan."
    is GeminiException -> e.message ?: "Terjadi kesalahan pada Gemini."
    else -> "Terjadi kesalahan: ${e.message ?: e.javaClass.simpleName}"
}
