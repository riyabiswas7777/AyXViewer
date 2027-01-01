package ayx.viewer.player

import android.content.Context
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ActivePlaybackState(
    val boundVideoId: String? = null,
    val mediaUrl: String? = null,
    val isBuffering: Boolean = false,
    val isPlaying: Boolean = false,
    val firstFrameRendered: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.8f,
    val isMuted: Boolean = false,
    val isFullscreen: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Owns ONE reusable Media3 ExoPlayer instance for the whole app lifecycle.
 * - Never recreated on Compose recomposition or scrolling.
 * - Guarantees zero simultaneous playback between feed and Liked player.
 * - Binds strictly by permanent videoId (never feed index!).
 */
@OptIn(UnstableApi::class)
class NativePlayerController(private val appContext: Context) {

    private val _state = MutableStateFlow(ActivePlaybackState())
    val state: StateFlow<ActivePlaybackState> = _state.asStateFlow()

    val exoPlayer: ExoPlayer by lazy {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                8_000,  // minBufferMs
                24_000, // maxBufferMs
                900,    // bufferForPlaybackMs (fast startup!)
                1_800,  // bufferForPlaybackAfterRebufferMs
            )
            .build()
        val mediaSourceFactory = DefaultMediaSourceFactory(appContext)
            .setDataSourceFactory(MediaCacheProvider.cacheDataSourceFactory(appContext))
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                addListener(playerListener)
            }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = dur,
                    errorMessage = if (playbackState == Player.STATE_READY) null else it.errorMessage,
                )
            }
        }

        override fun onRenderedFirstFrame() {
            _state.update { it.copy(firstFrameRendered = true, isBuffering = false, errorMessage = null) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = error.localizedMessage ?: "Media playback failed.",
                )
            }
        }
    }

    fun bindAndPlay(
        videoId: String,
        mediaUrl: String,
        startPositionMs: Long,
        autoplay: Boolean,
        defaultVolume: Float,
    ) {
        val current = _state.value
        if (current.boundVideoId == videoId && current.mediaUrl == mediaUrl && current.errorMessage == null) {
            if (autoplay && !exoPlayer.isPlaying) exoPlayer.play()
            return
        }
        exoPlayer.stop()
        val vol = if (current.isMuted) 0f else defaultVolume.coerceIn(0f, 1f)
        exoPlayer.volume = vol
        _state.value = ActivePlaybackState(
            boundVideoId = videoId,
            mediaUrl = mediaUrl,
            isBuffering = true,
            isPlaying = false,
            firstFrameRendered = false,
            positionMs = startPositionMs.coerceAtLeast(0L),
            durationMs = 0L,
            volume = defaultVolume.coerceIn(0f, 1f),
            isMuted = current.isMuted,
            isFullscreen = current.isFullscreen,
            errorMessage = null,
        )
        exoPlayer.setMediaItem(MediaItem.fromUri(mediaUrl))
        if (startPositionMs > 500L) exoPlayer.seekTo(startPositionMs)
        exoPlayer.playWhenReady = autoplay
        exoPlayer.prepare()
    }

    fun stopAndUnbind() {
        exoPlayer.pause()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _state.update {
            it.copy(
                boundVideoId = null,
                mediaUrl = null,
                isBuffering = false,
                isPlaying = false,
                firstFrameRendered = false,
                positionMs = 0L,
                durationMs = 0L,
                errorMessage = null,
            )
        }
    }

    fun pollPosition(): Pair<Long, Long> {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
        _state.update {
            it.copy(positionMs = pos, durationMs = dur, isPlaying = exoPlayer.isPlaying)
        }
        return pos to dur
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun seekTo(ms: Long) {
        exoPlayer.seekTo(ms.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = ms.coerceAtLeast(0L)) }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        exoPlayer.volume = clamped
        _state.update { it.copy(volume = clamped, isMuted = clamped <= 0.001f) }
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audio?.let {
            runCatching {
                val max = it.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                it.setStreamVolume(AudioManager.STREAM_MUSIC, (max * clamped).toInt(), 0)
            }
        }
    }

    fun toggleMute() {
        val nowMuted = !_state.value.isMuted
        exoPlayer.volume = if (nowMuted) 0f else _state.value.volume
        _state.update { it.copy(isMuted = nowMuted) }
    }

    fun setFullscreen(enabled: Boolean) {
        _state.update { it.copy(isFullscreen = enabled) }
    }

    fun retry() {
        if (_state.value.mediaUrl == null) return
        _state.update { it.copy(errorMessage = null, isBuffering = true) }
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun pause() {
        exoPlayer.pause()
    }

    fun resumeIfBound(autoplay: Boolean) {
        if (_state.value.boundVideoId != null && _state.value.errorMessage == null && autoplay) {
            exoPlayer.play()
        }
    }

    fun release() {
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
    }
}
