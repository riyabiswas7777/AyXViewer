package ayx.viewer.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ayx.viewer.data.models.ViewerSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.viewerDataStore: DataStore<Preferences> by preferencesDataStore(name = "ayx_viewer_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_SOURCE_ID = stringPreferencesKey("default_source_id")
        val AGE_CONFIRMED = booleanPreferencesKey("age_confirmed")
        val AMOLED_THEME = booleanPreferencesKey("amoled_theme")
        val PINK_ACCENT = booleanPreferencesKey("pink_accent")
        val PALETTE_ID = stringPreferencesKey("palette_id")
        val LOADING_SHAPES_ON = booleanPreferencesKey("loading_shapes_on")
        val LOADING_SHAPE_SET = intPreferencesKey("loading_shape_set")
        val DYNAMIC_CONTROLS = booleanPreferencesKey("dynamic_controls")
        val FULLSCREEN_MODE = booleanPreferencesKey("fullscreen_mode")
        val AUTOPLAY = booleanPreferencesKey("autoplay")
        val DEFAULT_VOLUME = floatPreferencesKey("default_volume")
        val PREFERRED_QUALITY = stringPreferencesKey("preferred_quality")
        val ALLOW_LANDSCAPE = booleanPreferencesKey("allow_landscape")
        val SAFE_BROWSING = booleanPreferencesKey("safe_browsing_enabled")
        val THIRD_PARTY_COOKIES = booleanPreferencesKey("third_party_cookies")
        val AD_ENABLED = booleanPreferencesKey("ad_enabled")
        val AD_URL = stringPreferencesKey("ad_url")
        val STEP_DURATIONS = stringPreferencesKey("step_durations")
        val UNLOCK_MINUTES = intPreferencesKey("unlock_minutes")
        val FREE_TRIAL_MINUTES = intPreferencesKey("free_trial_minutes")
        val UNLOCKED_UNTIL_MS = longPreferencesKey("unlocked_until_ms")
        val SERVER_TIME_OFFSET_MS = longPreferencesKey("server_time_offset_ms")
        val RESTORED_PREV_INSTALL = booleanPreferencesKey("restored_prev_install")
        val LAST_SYNCED_AT_MS = longPreferencesKey("last_synced_at_ms")
        val IS_BANNED = booleanPreferencesKey("is_banned")
        val BACKEND_FORCE_LOCK = booleanPreferencesKey("backend_force_lock")
        val PENDING_SESSION_ID = stringPreferencesKey("pending_session_id")
        val LATEST_VERSION_CODE = intPreferencesKey("latest_version_code")
        val LATEST_VERSION_NAME = stringPreferencesKey("latest_version_name")
        val UPDATE_URL = stringPreferencesKey("update_url")
        val UPDATE_NOTES = stringPreferencesKey("update_notes")
        val FORCE_UPDATE = booleanPreferencesKey("force_update")
    }

    val settings: Flow<ViewerSettings> = context.viewerDataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences())
            else throw err
        }
        .map { p ->
            ViewerSettings(
                defaultSourceId = p[Keys.DEFAULT_SOURCE_ID] ?: "pin_porn",
                ageConfirmed = p[Keys.AGE_CONFIRMED] ?: false,
                amoledTheme = p[Keys.AMOLED_THEME] ?: true,
                pinkAccent = p[Keys.PINK_ACCENT] ?: true,
                paletteId = p[Keys.PALETTE_ID] ?: "mono_oled",
                loadingShapesOn = p[Keys.LOADING_SHAPES_ON] ?: true,
                loadingShapeSet = p[Keys.LOADING_SHAPE_SET] ?: 0,
                dynamicControls = p[Keys.DYNAMIC_CONTROLS] ?: true,
                fullscreenMode = p[Keys.FULLSCREEN_MODE] ?: false,
                autoplay = p[Keys.AUTOPLAY] ?: true,
                defaultVolume = (p[Keys.DEFAULT_VOLUME] ?: 0.8f).coerceIn(0f, 1f),
                preferredQuality = p[Keys.PREFERRED_QUALITY] ?: "Auto",
                allowLandscape = p[Keys.ALLOW_LANDSCAPE] ?: true,
                safeBrowsingEnabled = p[Keys.SAFE_BROWSING] ?: true,
                allowThirdPartyCookies = p[Keys.THIRD_PARTY_COOKIES] ?: false,
                adEnabled = p[Keys.AD_ENABLED] ?: true,
                adUrl = p[Keys.AD_URL] ?: "https://imayx.in/viewer",
                stepDurationsCsv = p[Keys.STEP_DURATIONS] ?: "30,20,30",
                unlockMinutes = (p[Keys.UNLOCK_MINUTES] ?: 90).coerceIn(5, 14400),
                freeTrialMinutes = (p[Keys.FREE_TRIAL_MINUTES] ?: 90).coerceIn(5, 14400),
                unlockedUntilMs = p[Keys.UNLOCKED_UNTIL_MS] ?: 0L,
                serverTimeOffsetMs = p[Keys.SERVER_TIME_OFFSET_MS] ?: 0L,
                restoredFromPreviousInstall = p[Keys.RESTORED_PREV_INSTALL] ?: false,
                lastSyncedAtMs = p[Keys.LAST_SYNCED_AT_MS] ?: 0L,
                isBanned = p[Keys.IS_BANNED] ?: false,
                backendForceLock = p[Keys.BACKEND_FORCE_LOCK] ?: false,
                pendingSessionId = p[Keys.PENDING_SESSION_ID] ?: "",
                latestVersionCode = p[Keys.LATEST_VERSION_CODE] ?: 0,
                latestVersionName = p[Keys.LATEST_VERSION_NAME] ?: "",
                updateUrl = p[Keys.UPDATE_URL] ?: "",
                updateNotes = p[Keys.UPDATE_NOTES] ?: "",
                forceUpdate = p[Keys.FORCE_UPDATE] ?: false,
            )
        }

    suspend fun setDefaultSource(sourceId: String) = update { it[Keys.DEFAULT_SOURCE_ID] = sourceId }
    suspend fun setAgeConfirmed(confirmed: Boolean) = update { it[Keys.AGE_CONFIRMED] = confirmed }
    suspend fun setAmoledTheme(enabled: Boolean) = update { it[Keys.AMOLED_THEME] = enabled }
    suspend fun setPinkAccent(enabled: Boolean) = update { it[Keys.PINK_ACCENT] = enabled }
    suspend fun setPaletteId(id: String) = update { it[Keys.PALETTE_ID] = id }
    suspend fun setLoadingShapesOn(enabled: Boolean) = update { it[Keys.LOADING_SHAPES_ON] = enabled }
    suspend fun setLoadingShapeSet(index: Int) = update { it[Keys.LOADING_SHAPE_SET] = index.coerceIn(0, 7) }
    suspend fun setDynamicControls(enabled: Boolean) = update { it[Keys.DYNAMIC_CONTROLS] = enabled }
    suspend fun setFullscreenMode(enabled: Boolean) = update { it[Keys.FULLSCREEN_MODE] = enabled }
    suspend fun setAutoplay(enabled: Boolean) = update { it[Keys.AUTOPLAY] = enabled }
    suspend fun setDefaultVolume(volume: Float) = update { it[Keys.DEFAULT_VOLUME] = volume.coerceIn(0f, 1f) }
    suspend fun setPreferredQuality(quality: String) = update { it[Keys.PREFERRED_QUALITY] = quality }
    suspend fun setAllowLandscape(enabled: Boolean) = update { it[Keys.ALLOW_LANDSCAPE] = enabled }
    suspend fun setSafeBrowsing(enabled: Boolean) = update { it[Keys.SAFE_BROWSING] = enabled }
    suspend fun setThirdPartyCookies(enabled: Boolean) = update { it[Keys.THIRD_PARTY_COOKIES] = enabled }
    suspend fun setPendingSession(sid: String) = update { it[Keys.PENDING_SESSION_ID] = sid }

    suspend fun applyRemoteAdConfig(
        enabled: Boolean,
        url: String,
        steps: List<Int>,
        unlockMin: Int,
        freeTrialMin: Int,
        forceLock: Boolean,
    ) = update {
        it[Keys.AD_ENABLED] = enabled
        if (url.startsWith("https://")) it[Keys.AD_URL] = url
        if (steps.isNotEmpty()) it[Keys.STEP_DURATIONS] = steps.joinToString(",")
        it[Keys.UNLOCK_MINUTES] = unlockMin.coerceIn(5, 14400)
        it[Keys.FREE_TRIAL_MINUTES] = freeTrialMin.coerceIn(5, 14400)
        it[Keys.BACKEND_FORCE_LOCK] = forceLock
    }

    suspend fun applyRemoteUpdateConfig(
        latestVersionCode: Int,
        latestVersionName: String,
        updateUrl: String,
        updateNotes: String,
        forceUpdate: Boolean,
    ) = update {
        it[Keys.LATEST_VERSION_CODE] = latestVersionCode.coerceAtLeast(0)
        it[Keys.LATEST_VERSION_NAME] = latestVersionName.trim()
        if (updateUrl.startsWith("https://")) it[Keys.UPDATE_URL] = updateUrl
        it[Keys.UPDATE_NOTES] = updateNotes.trim()
        it[Keys.FORCE_UPDATE] = forceUpdate
    }

    suspend fun grantVerifiedUnlock(
        unlockMinutes: Int,
        serverExpiresAtMs: Long,
        serverTimeMs: Long = 0L,
    ) = update {
        val localNow = System.currentTimeMillis()
        if (serverTimeMs > 0L) {
            it[Keys.SERVER_TIME_OFFSET_MS] = serverTimeMs - localNow
        }
        val effectiveNow = if (serverTimeMs > 0L) serverTimeMs else localNow
        val exp = if (serverExpiresAtMs > effectiveNow) serverExpiresAtMs else effectiveNow + unlockMinutes * 60_000L
        it[Keys.UNLOCKED_UNTIL_MS] = exp
        it[Keys.BACKEND_FORCE_LOCK] = false
        it[Keys.PENDING_SESSION_ID] = ""
        it[Keys.LAST_SYNCED_AT_MS] = localNow
    }

    suspend fun syncServerState(
        serverExpiresAtMs: Long,
        serverTimeMs: Long = 0L,
        restoredFromPreviousInstall: Boolean = false,
        isBanned: Boolean = false,
    ) = update {
        val localNow = System.currentTimeMillis()
        it[Keys.UNLOCKED_UNTIL_MS] = if (isBanned) 0L else serverExpiresAtMs.coerceAtLeast(0L)
        if (serverTimeMs > 0L) {
            it[Keys.SERVER_TIME_OFFSET_MS] = serverTimeMs - localNow
        }
        it[Keys.RESTORED_PREV_INSTALL] = restoredFromPreviousInstall
        it[Keys.IS_BANNED] = isBanned
        it[Keys.LAST_SYNCED_AT_MS] = localNow
    }

    private suspend fun update(block: (MutablePreferences) -> Unit) {
        context.viewerDataStore.edit(block)
    }
}
