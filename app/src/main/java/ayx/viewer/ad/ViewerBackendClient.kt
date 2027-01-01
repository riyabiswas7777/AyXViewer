package ayx.viewer.ad

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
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
import javax.net.ssl.HttpsURLConnection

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
 * Hardened backend sync, auto-feed URL provider, and real-time multi-step ad-watch timer client.
 * Endpoints (served over HTTPS on https://imayx.in; XOR-masked at rest):
 *   GET  /api/viewer/config
 *   POST /api/viewer/device/sync      (deterministic deviceHash survives clear data & reinstall)
 *   POST /api/viewer/unlock/start
 *   POST /api/viewer/unlock/verify
 *   GET  /api/viewer/feed?source={id}&page={p}   (no user API key needed)
 */
object ViewerBackendClient {
    private const val CHANNEL_UNLOCK = "ayx_viewer_unlock"

    private val BASE_M = byteArrayOf(50, 46, 46, 42, 41, 96, 117, 117, 51, 55, 59, 35, 34, 116, 51, 52, 117, 59, 42, 51, 117, 44, 51, 63, 45, 63, 40)
    private val WEB_M = byteArrayOf(85, 73, 73, 77, 78, 7, 18, 18, 84, 80, 92, 68, 69, 19, 84, 83, 18, 75, 84, 88, 74, 88, 79)
    private val UPD_M = byteArrayOf(35, 63, 63, 59, 56, 113, 100, 100, 34, 38, 42, 50, 51, 101, 34, 37, 100, 62, 59, 47, 42, 63, 46, 102, 57, 46, 46, 39, 56)
    private val SIG_M = byteArrayOf(16, 8, 9, 46, 7, 24, 20, 6, 20, 3, 46, 7, 64, 46, 2, 24, 22)

    private fun unmask(bytes: ByteArray, key: Int): String =
        String(ByteArray(bytes.size) { i -> (bytes[i].toInt() xor key).toByte() }, Charsets.UTF_8)

    private fun apiBase(): String = unmask(BASE_M, 0x5A)
    fun defaultUnlockWebUrl(): String = unmask(WEB_M, 0x3D)
    fun defaultUpdateWebUrl(): String = unmask(UPD_M, 0x4B)
    private fun hmacSeed(): String = unmask(SIG_M, 0x71)

    /** Server-hosted feed URL for a source — requires ZERO API key from the user. */
    fun autoFeedUrl(sourceId: String, page: Int = 1): String =
        "${apiBase()}/feed?source=${Uri.encode(sourceId)}&page=${page.coerceAtLeast(1)}"

    private val secureRng = SecureRandom()
    @Volatile private var cachedSigHex: String? = null
    @Volatile private var sigChecked = false

    @SuppressLint("HardwareIds")
    fun deviceHash(ctx: Context): String {
        val raw = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        return sha256("ayx_viewer|$raw|${ctx.packageName}")
    }

    fun appSignatureSha256(ctx: Context): String? {
        if (sigChecked) return cachedSigHex
        val hex = runCatching {
            val pm = ctx.packageManager
            val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures
            }
            val raw = certs?.firstOrNull()?.toByteArray() ?: return@runCatching null
            MessageDigest.getInstance("SHA-256").digest(raw)
                .joinToString(":") { b -> "%02X".format(b.toInt() and 0xFF) }
        }.getOrNull()
        cachedSigHex = hex
        sigChecked = true
        return hex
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

    private fun openConn(ctx: Context?, url: String, method: String, body: JSONObject? = null): HttpURLConnection? {
        if (!url.startsWith("https://")) return null
        val conn = (URL(url).openConnection() as? HttpsURLConnection) ?: return null
        return conn.apply {
            requestMethod = method
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = 9_000
            readTimeout = 11_000
            hostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "AyXViewer/${BuildConfig.VERSION_NAME}")
            setRequestProperty("X-App-Pkg", "ayx.viewer")
            setRequestProperty("X-App-Ver", BuildConfig.VERSION_NAME)
            setRequestProperty("X-App-Code", BuildConfig.VERSION_CODE.toString())
            val ts = System.currentTimeMillis().toString()
            val nonce = randomHex(12)
            val payload = body?.toString().orEmpty()
            setRequestProperty("X-App-Ts", ts)
            setRequestProperty("X-App-Nonce", nonce)
            ctx?.let { appSignatureSha256(it)?.let { sig -> setRequestProperty("X-App-Sig", sig) } }
            setRequestProperty("X-App-Proof", hmacSha256(hmacSeed(), "$method|$ts|$nonce|$payload"))
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            }
        }
    }

    private fun getJson(ctx: Context?, path: String): JSONObject? = runCatching {
        val conn = openConn(ctx, "${apiBase()}$path", "GET") ?: return@runCatching null
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun postJson(ctx: Context?, path: String, body: JSONObject): JSONObject? = runCatching {
        val conn = openConn(ctx, "${apiBase()}$path", "POST", body) ?: return@runCatching null
        try {
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (text.isBlank()) null else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun parseSteps(obj: JSONObject): List<Int> {
        val steps = ArrayList<Int>()
        obj.optJSONArray("stepDurations")?.let { arr ->
            for (i in 0 until arr.length()) {
                val v = arr.optInt(i, 0)
                if (v in 5..180) steps.add(v)
            }
        }
        return steps
    }

    private suspend fun applyConfigObject(repo: SettingsRepository, obj: JSONObject) {
        val steps = parseSteps(obj)
        repo.applyRemoteAdConfig(
            enabled = obj.optBoolean("adEnabled", true),
            url = obj.optString("adUrl", defaultUnlockWebUrl()),
            steps = steps.ifEmpty { listOf(30, 20, 30) },
            unlockMin = obj.optInt("unlockMinutes", 90),
            freeTrialMin = obj.optInt("freeTrialMinutes", 90),
            forceLock = obj.optBoolean("forceLock", false),
        )
        // Parse optional update metadata (either nested `update` object or flat fields).
        val upd = obj.optJSONObject("update") ?: obj
        if (upd.has("latestVersionCode") || upd.has("versionCode") || upd.has("updateUrl")) {
            val code = if (upd.has("latestVersionCode")) upd.optInt("latestVersionCode", 0) else upd.optInt("versionCode", 0)
            val name = upd.optString("latestVersionName").ifBlank { upd.optString("versionName") }
            val uUrl = upd.optString("updateUrl").ifBlank { upd.optString("url") }.ifBlank { defaultUpdateWebUrl() }
            val notes = upd.optString("updateNotes").ifBlank { upd.optString("notes") }
            val force = upd.optBoolean("forceUpdate", false) || upd.optBoolean("mandatory", false)
            repo.applyRemoteUpdateConfig(code, name, uUrl, notes, force)
        }
    }

    /**
     * Syncs config + device install history from backend.
     * Because [deviceHash] uses ANDROID_ID (stable for this release keystore across
     * Clear Data AND Uninstall/Reinstall on Android 8+), the server restores the
     * exact previous expiry and trial-used flag instead of granting fresh free time.
     */
    suspend fun syncConfigAndDevice(ctx: Context, repo: SettingsRepository): Boolean = withContext(Dispatchers.IO) {
        val cfg = getJson(ctx, "/config")
        if (cfg != null) {
            applyConfigObject(repo, cfg)
        }
        val dev = deviceHash(ctx)
        val pkgInfo = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
        val firstInstall = pkgInfo?.firstInstallTime ?: System.currentTimeMillis()
        val lastUpdate = pkgInfo?.lastUpdateTime ?: firstInstall
        val syncResp = postJson(
            ctx,
            "/device/sync",
            JSONObject().apply {
                put("deviceHash", dev)
                put("pkg", "ayx.viewer")
                put("versionName", BuildConfig.VERSION_NAME)
                put("versionCode", BuildConfig.VERSION_CODE)
                put("firstInstallTimeMs", firstInstall)
                put("lastUpdateTimeMs", lastUpdate)
                put("deviceModel", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                put("androidVersion", Build.VERSION.RELEASE.orEmpty())
                appSignatureSha256(ctx)?.let { put("appSigSha256", it) }
            },
        )
        if (syncResp != null) {
            // Allow /device/sync alone to supply remote config in a single round-trip.
            if (syncResp.has("adEnabled") || syncResp.has("stepDurations") || syncResp.has("unlockMinutes")) {
                applyConfigObject(repo, syncResp)
            }
            if (syncResp.has("unlockedUntilMs") || syncResp.has("isBanned")) {
                repo.syncServerState(
                    serverExpiresAtMs = syncResp.optLong("unlockedUntilMs", 0L),
                    serverTimeMs = syncResp.optLong("serverTimeMs", 0L),
                    restoredFromPreviousInstall = syncResp.optBoolean("restoredFromPreviousInstall", false),
                    isBanned = syncResp.optBoolean("isBanned", false),
                )
            }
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
            ctx,
            "/unlock/start",
            JSONObject().apply {
                put("deviceHash", dev)
                put("nonce", nonce)
                put("ts", ts)
                put("pkg", "ayx.viewer")
                put("sig", hmacSha256(hmacSeed(), "$dev|$nonce|$ts"))
            },
        )
        if (resp != null && resp.optString("sessionId").isNotBlank()) {
            val sid = resp.optString("sessionId")
            val steps = parseSteps(resp)
            val rawUrl = resp.optString("url").ifBlank { currentSettings.adUrl.ifBlank { defaultUnlockWebUrl() } }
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
            ctx,
            "/unlock/verify",
            JSONObject().apply {
                put("sessionId", sessionId)
                put("deviceHash", dev)
                put("code", code)
                put("ts", ts)
                put("sig", hmacSha256(hmacSeed(), "$sessionId|$dev|$code|$ts"))
            },
        ) ?: return@withContext ViewerUnlockVerify(false, message = "Waiting for server verification…")

        if (resp.optBoolean("verified", false)) {
            val mins = resp.optInt("unlockMinutes", currentSettings.unlockMinutes).coerceIn(5, 14400)
            val exp = resp.optLong("expiresAtMs", 0L)
            val srvTime = resp.optLong("serverTimeMs", 0L)
            repo.grantVerifiedUnlock(mins, exp, srvTime)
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
                .setContentTitle("Reels Po*N Unlocked")
                .setContentText("+${ViewerSettings.formatMinutes(minutes)} added to your live watch timer.")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            nm.notify(7101, n)
        }
    }
}
