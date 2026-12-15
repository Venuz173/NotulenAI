package com.geochem.notulenai.core

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class ReleaseInfo(
    val tag: String,
    val name: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    val pageUrl: String,
    val publishedAt: String,
)

/**
 * Cek versi terbaru di GitHub Releases. Hanya membaca nomor versi dan catatan rilis;
 * tidak ada data rapat yang dikirim.
 */
class UpdateChecker(private val http: HttpClient, val owner: String = OWNER, val repo: String = REPO) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun latest(): ReleaseInfo {
        val res = http.get("https://api.github.com/repos/$owner/$repo/releases/latest") {
            header("Accept", "application/vnd.github+json")
            header("User-Agent", "NotulenAI-Android")
        }
        val code = res.status.value
        if (code == 404) throw GeminiException("Belum ada rilis di GitHub.", code)
        if (code !in 200..299) throw GeminiException("GitHub mengembalikan galat $code. Coba lagi nanti.", code)
        val o = json.parseToJsonElement(res.bodyAsText()).jsonObject
        val apk = o["assets"]?.jsonArray?.map { it.jsonObject }
            ?.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(".apk", ignoreCase = true) == true }
        return ReleaseInfo(
            tag = o["tag_name"]?.jsonPrimitive?.content.orEmpty(),
            name = o["name"]?.jsonPrimitive?.content.orEmpty(),
            notes = o["body"]?.jsonPrimitive?.content.orEmpty(),
            apkUrl = apk?.get("browser_download_url")?.jsonPrimitive?.content.orEmpty(),
            apkName = apk?.get("name")?.jsonPrimitive?.content.orEmpty(),
            apkSize = apk?.get("size")?.jsonPrimitive?.longOrNull ?: 0L,
            pageUrl = o["html_url"]?.jsonPrimitive?.content.orEmpty(),
            publishedAt = o["published_at"]?.jsonPrimitive?.content.orEmpty(),
        )
    }

    companion object {
        const val OWNER = "Venuz173"
        const val REPO = "NotulenAI"
        const val REPO_URL = "https://github.com/$OWNER/$REPO"
        const val ISSUES_URL = "$REPO_URL/issues"
        const val RELEASES_URL = "$REPO_URL/releases"
    }
}
