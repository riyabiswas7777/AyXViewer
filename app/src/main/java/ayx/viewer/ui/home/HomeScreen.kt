package ayx.viewer.ui.home

import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ayx.viewer.data.models.ViewerSettings
import ayx.viewer.player.NativeVideoSurface
import ayx.viewer.player.PlaybackMode
import ayx.viewer.player.PlayerController
import ayx.viewer.player.PlayerUiState
import ayx.viewer.player.WebViewPlayerSurface
import ayx.viewer.security.UrlValidator
import ayx.viewer.ui.components.BottomPlaybackBar
import ayx.viewer.ui.components.NetworkErrorOverlay
import ayx.viewer.ui.components.RightActionRail
import kotlinx.coroutines.delay

/**
 * Fullscreen viewing surface rendered inside the AyXlate Round-40 sheet frame.
 */
@Composable
fun HomeScreen(
    playerState: PlayerUiState,
    settings: ViewerSettings,
    likedCanonicalUrls: Set<String>,
    playerController: PlayerController,
    onLikeClick: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenOriginal: (String) -> Unit,
    onPageVisited: (url: String, title: String, sourceId: String, sourceName: String, error: String?) -> Unit,
    onDownloadRequested: (url: String, contentDisposition: String?, mimeType: String?, sourceName: String) -> Unit,
    onDirectStreamRequested: (String) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLiked = remember(playerState.currentUrl, likedCanonicalUrls) {
        val key = UrlValidator.canonicalKey(playerState.currentUrl)
        key.isNotBlank() && key in likedCanonicalUrls
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var fullscreenCustomView by remember { mutableStateOf<View?>(null) }

    LaunchedEffect(controlsVisible, interactionTick, settings.dynamicControls, playerState.mode, playerState.isPlaying) {
        if (settings.dynamicControls && controlsVisible && !playerState.isLoading && playerState.errorMessage == null) {
            if (playerState.mode == PlaybackMode.NATIVE_STREAM && playerState.isPlaying) {
                delay(3_500L)
                controlsVisible = false
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (fullscreenCustomView != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { fullscreenCustomView!! },
            )
        } else {
            when (playerState.mode) {
                PlaybackMode.NATIVE_STREAM -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                controlsVisible = !controlsVisible
                                interactionTick++
                            },
                    ) {
                        NativeVideoSurface(
                            url = playerState.currentUrl,
                            autoplay = settings.autoplay,
                            defaultVolume = settings.defaultVolume,
                            controller = playerController,
                            onError = {},
                        )
                    }
                }
                PlaybackMode.WEB -> {
                    WebViewPlayerSurface(
                        targetUrl = playerState.currentUrl,
                        requestKey = playerState.activeRequestKey,
                        safeBrowsingEnabled = settings.safeBrowsingEnabled,
                        allowThirdPartyCookies = settings.allowThirdPartyCookies,
                        controller = playerController,
                        onPageVisited = onPageVisited,
                        onDownloadRequested = onDownloadRequested,
                        onDirectStreamRequested = onDirectStreamRequested,
                        onFullscreenCustomView = { view -> fullscreenCustomView = view },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            if (playerState.isLoading) {
                LinearProgressIndicator(
                    progress = { (playerState.progress / 100f).coerceIn(0.05f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(2.dp),
                )
            }

            playerState.errorMessage?.let { err ->
                NetworkErrorOverlay(
                    message = err,
                    onRetry = { playerController.reload() },
                )
            }

            AnimatedVisibility(
                visible = controlsVisible || !settings.dynamicControls || playerState.mode == PlaybackMode.WEB,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp),
            ) {
                RightActionRail(
                    isLiked = isLiked,
                    onLike = { interactionTick++; onLikeClick() },
                    onCopyUrl = { interactionTick++; onCopyUrl(playerState.currentUrl) },
                    onOpenExternal = { interactionTick++; onOpenOriginal(playerState.currentUrl) },
                )
            }

            AnimatedVisibility(
                visible = controlsVisible || !settings.dynamicControls || playerState.mode == PlaybackMode.WEB,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (playerState.isFullscreen || settings.fullscreenMode) 14.dp else 94.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    BottomPlaybackBar(
                        state = playerState,
                        onTogglePlayPause = { interactionTick++; playerController.togglePlayPause() },
                        onSeekTo = { ms -> interactionTick++; playerController.seekTo(ms) },
                        onToggleFullscreen = { interactionTick++; onToggleFullscreen() },
                        onToggleMute = { interactionTick++; playerController.toggleMute() },
                        onVolumeChange = { vol -> interactionTick++; playerController.setVolume(vol) },
                        onWebBack = { interactionTick++; playerController.goBack() },
                        onReload = { interactionTick++; playerController.reload() },
                    )
                }
            }
        }
    }
}
