package ayx.viewer.ad

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import ayx.viewer.BuildConfig
import ayx.viewer.data.models.ViewerSettings
import ayx.viewer.data.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class ViewerUnlockStart(
    val ok: Boolean,
    val sessionId: String = "",
    val launchUrl: String = "",
    val stepDurations: List<Int> = emptyList(),
    val error: String = "",
)

data class ViewerUnlockVerify(
    val verified: Boolean,
    val unlockMinutes: Int = 0,
    val expiresAtMs: Long = 0L,
    val message: String = "",
)

/**
 * Backend sync & real-time 3-step ad-watch timer client matching AyXlate's server protocol.
 * Backend endpoints (configurable on https://imayx.in):
 *   GET  /api/viewer/config
 *   POST /api/viewer/device/sync
 *   POST /api/viewer/unlock/start
 *   POST /api/viewer/unlock/verify
 */
object ViewerBackendClient {
    private const val API_BASE = "https://imayx.in/api/viewer"
    private const val UNLOCK_WEB_URL = "https://imayx.in/viewer"
    private const val CHANNEL_UNLOCK = "ayx_viewer_unlock"

    private val secureRng = SecureRandom()

    @SuppressLint("HardwareIds")
    fun deviceHash(ctx: Context): String {
        val raw = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        return sha256("ayx_viewer|$raw|${ctx.packageName}")
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun hmacSha256(key: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun randomHex(bytes: Int): String =
        ByteArray(bytes).also { secureRng.nextBytes(it) }.joinToString("") { "%02x".format(it) }

    private fun openConn(url: String, method: String, body: JSONObject? = null): HttpURLConnection? {
        if (!url.startsWith("https://")) return null
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 9_000
            readTimeout = 11_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "AyXViewer/${BuildConfig.VERSION_NAME}")
            setRequestProperty("X-App-Pkg", "ayx.viewer")
            val ts = System.currentTimeMillis().toString()
            val payload = body?.toString().orEmpty()
            setRequestProperty("X-App-Ts", ts)
            setRequestProperty("X-App-Sig", hmacSha256("ayx_viewer_v1_sig", "$method|$ts|$payload"))
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            }
        }
    }

    private fun getJson(path: String): JSONObject? = runCatching {
        val conn = openConn("$API_BASE$path", "GET") ?: return@runCatching null
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun postJson(path: String, body: JSONObject): JSONObject? = runCatching {
        val conn = openConn("$API_BASE$path", "POST", body) ?: return@runCatching null
        try {
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (text.isBlank()) null else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    suspend fun syncConfigAndDevice(ctx: Context, repo: SettingsRepository): Boolean = withContext(Dispatchers.IO) {
        val cfg = getJson("/config")
        if (cfg != null) {
            val steps = ArrayList<Int>()
            cfg.optJSONArray("stepDurations")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val v = arr.optInt(i, 0)
                    if (v in 5..180) steps.add(v)
                }
            }
            repo.applyRemoteAdConfig(
                enabled = cfg.optBoolean("adEnabled", true),
                url = cfg.optString("adUrl", UNLOCK_WEB_URL),
                steps = steps.ifEmpty { listOf(30, 20, 30) },
                unlockMin = cfg.optInt("unlockMinutes", 90),
                freeTrialMin = cfg.optInt("freeTrialMinutes", 90),
                forceLock = cfg.optBoolean("forceLock", false),
            )
        }
        val dev = deviceHash(ctx)
        val firstInstall = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).firstInstallTime
        }.getOrDefault(System.currentTimeMillis())
        val syncResp = postJson(
            "/device/sync",
            JSONObject().apply {
                put("deviceHash", dev)
                put("pkg", "ayx.viewer")
                put("versionCode", BuildConfig.VERSION_CODE)
                put("firstInstallTimeMs", firstInstall)
            },
        )
        if (syncResp != null && syncResp.has("unlockedUntilMs")) {
            repo.syncServerExpiry(syncResp.optLong("unlockedUntilMs", 0L))
        }
        cfg != null || syncResp != null
    }

    suspend fun startUnlockSession(
        ctx: Context,
        repo: SettingsRepository,
        currentSettings: ViewerSettings,
    ): ViewerUnlockStart = withContext(Dispatchers.IO) {
        val dev = deviceHash(ctx)
        val nonce = randomHex(16)
        val ts = System.currentTimeMillis()
        val resp = postJson(
            "/unlock/start",
            JSONObject().apply {
                put("deviceHash", dev)
                put("nonce", nonce)
                put("ts", ts)
                put("pkg", "ayx.viewer")
                put("sig", hmacSha256("ayx_viewer_v1_sig", "$dev|$nonce|$ts"))
            },
        )
        if (resp != null && resp.optString("sessionId").isNotBlank()) {
            val sid = resp.optString("sessionId")
            val steps = ArrayList<Int>()
            resp.optJSONArray("stepDurations")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val v = arr.optInt(i, 0)
                    if (v in 5..180) steps.add(v)
                }
            }
            val rawUrl = resp.optString("url").ifBlank { currentSettings.adUrl.ifBlank { UNLOCK_WEB_URL } }
            val sep = if (rawUrl.contains("?")) "&" else "?"
            val finalUrl = if (rawUrl.contains("sid=")) rawUrl else "$rawUrl${sep}sid=${Uri.encode(sid)}&d=${Uri.encode(dev)}"
            repo.setPendingSession(sid)
            return@withContext ViewerUnlockStart(
                ok = true,
                sessionId = sid,
                launchUrl = finalUrl,
                stepDurations = steps.ifEmpty { currentSettings.stepDurations },
            )
        }
        val err = resp?.optJSONObject("error")?.optString("message").orEmpty()
            .ifBlank { "Ad unlock backend (/api/viewer/unlock/start) not ready yet." }
        ViewerUnlockStart(ok = false, error = err)
    }

    suspend fun verifyUnlockSession(
        ctx: Context,
        repo: SettingsRepository,
        currentSettings: ViewerSettings,
        sessionId: String,
        code: String = "",
    ): ViewerUnlockVerify = withContext(Dispatchers.IO) {
        if (sessionId.isBlank()) return@withContext ViewerUnlockVerify(false, message = "No active session")
        val dev = deviceHash(ctx)
        val ts = System.currentTimeMillis()
        val resp = postJson(
            "/unlock/verify",
            JSONObject().apply {
                put("sessionId", sessionId)
                put("deviceHash", dev)
                put("code", code)
                put("ts", ts)
                put("sig", hmacSha256("ayx_viewer_v1_sig", "$sessionId|$dev|$code|$ts"))
            },
        ) ?: return@withContext ViewerUnlockVerify(false, message = "Waiting for server verification…")

        if (resp.optBoolean("verified", false)) {
            val mins = resp.optInt("unlockMinutes", currentSettings.unlockMinutes).coerceIn(5, 14400)
            val exp = resp.optLong("expiresAtMs", 0L)
            repo.grantVerifiedUnlock(mins, exp)
            postUnlockNotification(ctx, mins)
            return@withContext ViewerUnlockVerify(
                verified = true,
                unlockMinutes = mins,
                expiresAtMs = exp,
                message = "Unlocked +${ViewerSettings.formatMinutes(mins)}!",
            )
        }
        val msg = resp.optString("message").ifBlank {
            resp.optJSONObject("error")?.optString("message").orEmpty()
        }.ifBlank { "Complete all ad steps in browser first." }
        ViewerUnlockVerify(false, message = msg)
    }

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_UNLOCK, "Unlock Timer", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Alerts when ad verification finishes and watch time is added"
                },
            )
        }
    }

    private fun postUnlockNotification(ctx: Context, minutes: Int) {
        runCatching {
            ensureChannel(ctx)
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            val n = NotificationCompat.Builder(ctx, CHANNEL_UNLOCK)
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle("AyX Viewer Unlocked")
                .setContentText("+${ViewerSettings.formatMinutes(minutes)} added to your live watch timer.")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            nm.notify(7101, n)
        }
    }
}
