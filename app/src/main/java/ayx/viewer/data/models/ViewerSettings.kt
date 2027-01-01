package ayx.viewer.data.models

import java.util.Locale

data class ViewerSettings(
    val defaultSourceId: String = "pin_porn",
    val ageConfirmed: Boolean = false,
    val amoledTheme: Boolean = true,
    val pinkAccent: Boolean = true,
    val paletteId: String = "mono_oled",
    val loadingShapesOn: Boolean = true,
    val loadingShapeSet: Int = 0,
    val dynamicControls: Boolean = true,
    val fullscreenMode: Boolean = false,
    val autoplay: Boolean = true,
    val defaultVolume: Float = 0.8f,
    val preferredQuality: String = "Auto",
    val allowLandscape: Boolean = true,
    val safeBrowsingEnabled: Boolean = true,
    val allowThirdPartyCookies: Boolean = false,
    // Backend-managed real-time 3-step ad-watch timer settings
    val adEnabled: Boolean = true,
    val adUrl: String = "https://imayx.in/viewer",
    val stepDurationsCsv: String = "30,20,30",
    val unlockMinutes: Int = 90,
    val freeTrialMinutes: Int = 90,
    val unlockedUntilMs: Long = 0L,
    val serverTimeOffsetMs: Long = 0L,
    val restoredFromPreviousInstall: Boolean = false,
    val lastSyncedAtMs: Long = 0L,
    val isBanned: Boolean = false,
    val backendForceLock: Boolean = false,
    val pendingSessionId: String = "",
    // Backend-pushed app update metadata (opens update-reels in external browser)
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val updateUrl: String = "",
    val updateNotes: String = "",
    val forceUpdate: Boolean = false,
) {
    val stepDurations: List<Int>
        get() = stepDurationsCsv.split(",")
            .mapNotNull { it.trim().toIntOrNull()?.coerceIn(5, 180) }
            .ifEmpty { listOf(30, 20, 30) }

    fun hasUpdateAvailable(currentVersionCode: Int): Boolean =
        latestVersionCode > currentVersionCode

    /** Uses server clock offset so rolling back the phone clock cannot extend unlocked watch time. */
    fun effectiveNowMs(localNowMs: Long = System.currentTimeMillis()): Long =
        localNowMs + serverTimeOffsetMs

    fun isUnlocked(localNowMs: Long = System.currentTimeMillis()): Boolean =
        !isBanned && (!adEnabled || (!backendForceLock && effectiveNowMs(localNowMs) < unlockedUntilMs))

    fun formatLiveCountdown(localNowMs: Long = System.currentTimeMillis()): String {
        val remain = (unlockedUntilMs - effectiveNowMs(localNowMs)).coerceAtLeast(0L)
        val totalSec = remain / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    companion object {
        val QUALITY_OPTIONS = listOf("Auto", "1080p", "720p", "480p", "Data Saver")

        fun formatMinutes(minutes: Int): String {
            val h = minutes / 60
            val m = minutes % 60
            return when {
                h > 0 && m > 0 -> "${h}h ${m}m"
                h > 0 -> "${h}h"
                else -> "${m}m"
            }
        }
    }
}
