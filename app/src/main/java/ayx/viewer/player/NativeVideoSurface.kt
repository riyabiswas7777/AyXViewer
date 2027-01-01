package ayx.viewer.player

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import ayx.viewer.ui.components.NetworkErrorOverlay
import ayx.viewer.ui.components.ViewerLoadingIndicator
import coil.compose.AsyncImage

/**
 * Pure native Media3 PlayerView bound to the single reusable ExoPlayer instance.
 * - Shows thumbnail immediately until the very first video frame renders (zero black flash!).
 * - Keeps exact aspect ratio without stretching.
 * - Never creates a new ExoPlayer on recomposition.
 */
@OptIn(UnstableApi::class)
@Composable
fun NativeVideoSurface(
    videoId: String,
    thumbnailUrl: String?,
    isActive: Boolean,
    playbackState: ActivePlaybackState,
    controller: NativePlayerController,
    loadingShapesOn: Boolean,
    loadingShapeSet: Int,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isBoundHere = isActive && playbackState.boundVideoId == videoId
    val showVideo = isBoundHere && playbackState.firstFrameRendered && playbackState.errorMessage == null

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (isBoundHere && playbackState.errorMessage == null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        keepScreenOn = true
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        player = controller.exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== controller.exoPlayer) {
                        view.player = controller.exoPlayer
                    }
                },
            )
        }

        // Instant cached thumbnail eliminates black transitions while ExoPlayer buffers frame 1
        AnimatedVisibility(
            visible = !showVideo && playbackState.errorMessage == null,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
        ) {
            if (!thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                )
            } else {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }
        }

        if (isBoundHere && playbackState.isBuffering && playbackState.errorMessage == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                ViewerLoadingIndicator(enabled = loadingShapesOn, shapeSet = loadingShapeSet)
            }
        }

        if (isBoundHere && playbackState.errorMessage != null) {
            NetworkErrorOverlay(
                message = playbackState.errorMessage,
                onRetry = onRetry,
            )
        }
    }
}
