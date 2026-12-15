package com.geochem.notulenai.update

import com.geochem.notulenai.BuildConfig
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.core.ReleaseInfo
import com.geochem.notulenai.core.UpdateChecker
import com.geochem.notulenai.core.isNewerVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Cek versi baru di GitHub Releases (hanya versi GitHub; versi Play diperbarui lewat Play). */
class UpdateManager(private val app: NotulenApp) {

    /** Rilis yang lebih baru dari versi terpasang, bila ada. Dipakai banner di Beranda. */
    val available = MutableStateFlow<ReleaseInfo?>(null)

    private val checker by lazy { UpdateChecker(app.http) }

    val currentVersion: String get() = BuildConfig.VERSION_NAME.removeSuffix("-debug")

    /** Mengembalikan info rilis terbaru (lebih baru atau tidak). Melempar galat bila gagal. */
    suspend fun check(): ReleaseInfo {
        val latest = checker.latest()
        app.settings.lastUpdateCheck = System.currentTimeMillis()
        available.value = if (isNewerVersion(latest.tag, currentVersion)) latest else null
        return latest
    }

    fun isNewer(r: ReleaseInfo) = isNewerVersion(r.tag, currentVersion)

    /** Cek otomatis saat app dibuka, paling sering sekali sehari. */
    fun autoCheckIfDue() {
        if (!BuildConfig.SELF_UPDATE || !app.settings.autoUpdate) return
        val day = 24 * 60 * 60 * 1000L
        if (System.currentTimeMillis() - app.settings.lastUpdateCheck < day) return
        app.appScope.launch { runCatching { check() } }
    }
}
