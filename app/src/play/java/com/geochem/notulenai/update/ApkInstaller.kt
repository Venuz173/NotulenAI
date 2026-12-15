package com.geochem.notulenai.update

import android.content.Context
import com.geochem.notulenai.core.ReleaseInfo

/**
 * Versi Play Store: tidak ada pengunduh APK (kebijakan Play melarang pembaruan di luar Play).
 * Antarmukanya sama dengan versi GitHub supaya kode layar tidak bercabang.
 */
object ApkInstaller {
    const val ENABLED = false

    sealed interface Progress {
        data class Downloading(val fraction: Float?) : Progress
        data object NeedPermission : Progress
        data object Installing : Progress
        data class Failed(val message: String) : Progress
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun downloadAndInstall(ctx: Context, r: ReleaseInfo, onProgress: (Progress) -> Unit) {
        onProgress(Progress.Failed("Perbarui Notulen AI lewat Google Play."))
    }
}
