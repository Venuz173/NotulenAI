package com.geochem.notulenai.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.geochem.notulenai.core.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Versi GitHub: unduh APK dari GitHub Releases lalu buka pemasang Android. */
object ApkInstaller {
    const val ENABLED = true

    sealed interface Progress {
        data class Downloading(val fraction: Float?) : Progress
        data object NeedPermission : Progress
        data object Installing : Progress
        data class Failed(val message: String) : Progress
    }

    private fun target(ctx: Context, r: ReleaseInfo): File {
        val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!!
        return File(dir, r.apkName.ifBlank { "NotulenAI-${r.tag}.apk" })
    }

    /** Unduh (DownloadManager), lalu pasang. Melaporkan kemajuan lewat [onProgress]. */
    suspend fun downloadAndInstall(ctx: Context, r: ReleaseInfo, onProgress: (Progress) -> Unit) {
        if (r.apkUrl.isBlank()) return onProgress(Progress.Failed("Rilis ini belum punya file APK."))
        val file = target(ctx, r)
        if (!(file.exists() && file.length() == r.apkSize && r.apkSize > 0)) {
            file.delete()
            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(r.apkUrl))
                .setTitle("Notulen AI ${r.tag}")
                .setDescription("Mengunduh pembaruan")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(file))
            val id = dm.enqueue(req)
            onProgress(Progress.Downloading(null))
            while (true) {
                delay(500)
                val (status, done, total) = withContext(Dispatchers.IO) {
                    dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                        if (!c.moveToFirst()) Triple(DownloadManager.STATUS_FAILED, 0L, 0L)
                        else Triple(
                            c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                            c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                            c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                        )
                    } ?: Triple(DownloadManager.STATUS_FAILED, 0L, 0L)
                }
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> break
                    DownloadManager.STATUS_FAILED -> return onProgress(Progress.Failed("Unduhan gagal. Periksa koneksi internet lalu coba lagi."))
                    else -> onProgress(Progress.Downloading(if (total > 0) done.toFloat() / total else null))
                }
            }
        }
        install(ctx, file, onProgress)
    }

    private fun install(ctx: Context, file: File, onProgress: (Progress) -> Unit) {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            onProgress(Progress.NeedPermission)
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        onProgress(Progress.Installing)
        ctx.startActivity(i)
    }
}
