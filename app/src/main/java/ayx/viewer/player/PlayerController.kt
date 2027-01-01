package ayx.viewer.player

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.webkit.WebView
import androidx.compose.runtime.Stable
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PlaybackMode {
    WEB,
    NATIVE_STREAM,
}

@Stable
data class PlayerUiState(
    val mode: PlaybackMode = PlaybackMode.WEB,
    val currentUrl: String = "",
    val pageTitle: String = "",
    val sourceId: String = "tik_porn",
    val sourceName: String = "Tik.Porn",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.8f,
    val isMuted: Boolean = false,
    val isFullscreen: Boolean = false,
    val errorMessage: String? = null,
    val favicon: Bitmap? = null,
    val activeRequestKey: Int = 0,
)

/**
 * Coordinates playback state cleanly between the reusable WebView and Media3 ExoPlayer.
 * Does not fabricate durations or inject scripts into third-party pages.
 */
class PlayerController(private val appContext: Context) {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    var webViewRef: WebView? = null
    var exoPlayerRef: ExoPlayer? = null

    fun update(transform: (PlayerUiState) -> PlayerUiState) {
        _state.update(transform)
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped, isMuted = clamped <= 0.001f) }
        exoPlayerRef?.volume = clamped
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio != null && _state.value.mode == PlaybackMode.WEB) {
            runCatching {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (max * clamped).toInt(), 0)
            }
        }
    }

    fun toggleMute() {
        val currentlyMuted = _state.value.isMuted
        if (currentlyMuted) {
            setVolume(0.8f)
        } else {
            _state.update { it.copy(isMuted = true) }
            exoPlayerRef?.volume = 0f
            val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audio != null && _state.value.mode == PlaybackMode.WEB) {
                runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
            }
        }
    }

    fun togglePlayPause() {
        val player = exoPlayerRef ?: return
        if (_state.value.mode != PlaybackMode.NATIVE_STREAM) return
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayerRef ?: return
        if (_state.value.mode != PlaybackMode.NATIVE_STREAM) return
        player.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun goBack(): Boolean {
        if (_state.value.mode == PlaybackMode.NATIVE_STREAM) {
            _state.update { it.copy(mode = PlaybackMode.WEB, isPlaying = false, errorMessage = null) }
            exoPlayerRef?.pause()
            return true
        }
        val wv = webViewRef ?: return false
        if (wv.canGoBack()) {
            wv.goBack()
            return true
        }
        return false
    }

    fun reload() {
        if (_state.value.mode == PlaybackMode.NATIVE_STREAM) {
            exoPlayerRef?.let {
                it.prepare()
                it.play()
            }
            return
        }
        _state.update { it.copy(errorMessage = null, isLoading = true) }
        webViewRef?.reload()
    }

    fun pauseActivePlayback() {
        exoPlayerRef?.pause()
        webViewRef?.onPause()
    }

    fun resumeActivePlayback(autoplay: Boolean) {
        webViewRef?.onResume()
        if (_state.value.mode == PlaybackMode.NATIVE_STREAM && autoplay) {
            exoPlayerRef?.play()
        }
    }

    fun clearWebViewCacheAndCookies(clearCookies: Boolean) {
        webViewRef?.clearCache(true)
        webViewRef?.clearHistory()
        if (clearCookies) {
            runCatching {
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.CookieManager.getInstance().flush()
            }
        }
    }

    fun release() {
        exoPlayerRef?.release()
        exoPlayerRef = null
        webViewRef?.let { wv ->
            runCatching {
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.removeAllViews()
                wv.destroy()
            }
        }
        webViewRef = null
    }
}
