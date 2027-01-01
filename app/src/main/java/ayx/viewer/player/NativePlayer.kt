package ayx.viewer.player

import android.content.Context
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import ayx.viewer.theme.AyXColors
import kotlinx.coroutines.delay

/**
 * Reusable Media3 ExoPlayer surface for direct HTTPS video streams (.mp4, .m3u8, .webm).
 * Preserves aspect ratio without stretching and syncs real playback telemetry to [controller].
 */
@OptIn(UnstableApi::class)
@Composable
fun NativeVideoSurface(
    url: String,
    autoplay: Boolean,
    defaultVolume: Float,
    controller: PlayerController,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val exoPlayer = remember(context) {
        buildExoPlayer(context).also {
            controller.exoPlayerRef = it
        }
    }

    LaunchedEffect(url, autoplay) {
        if (url.isBlank()) return@LaunchedEffect
        val item = MediaItem.fromUri(url)
        exoPlayer.volume = defaultVolume.coerceIn(0f, 1f)
        exoPlayer.setMediaItem(item)
        exoPlayer.playWhenReady = autoplay
        exoPlayer.prepare()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                controller.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val loading = playbackState == Player.STATE_BUFFERING
                val duration = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                controller.update {
                    it.copy(
                        isLoading = loading,
                        durationMs = duration,
                        errorMessage = if (playbackState == Player.STATE_READY) null else it.errorMessage,
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val msg = error.localizedMessage ?: "Unable to play this video stream."
                controller.update { it.copy(isLoading = false, isPlaying = false, errorMessage = msg) }
                onError(msg)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.pause()
        }
    }

    // Lightweight position polling while native stream is visible.
    LaunchedEffect(exoPlayer) {
        while (true) {
            val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            controller.update {
                if (it.mode == PlaybackMode.NATIVE_STREAM) {
                    it.copy(positionMs = pos, durationMs = dur, isPlaying = exoPlayer.isPlaying)
                } else {
                    it
                }
            }
            delay(350L)
        }
    }

    AndroidView(
        modifier = modifier
            .fillMaxSize()
            .background(AyXColors.Background),
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                useController = false // Rendered by our minimal AMOLED Compose overlay
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                keepScreenOn = true
                player = exoPlayer
            }
        },
        update = { view ->
            if (view.player !== exoPlayer) {
                view.player = exoPlayer
            }
        },
    )
}

private fun buildExoPlayer(context: Context): ExoPlayer {
    val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()
    return ExoPlayer.Builder(context.applicationContext)
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(true)
        .build()
}
