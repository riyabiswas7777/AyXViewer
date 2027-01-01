package ayx.viewer.ui.likedplayer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ayx.viewer.data.models.LikedVideo
import ayx.viewer.data.models.ViewerSettings
import ayx.viewer.data.repository.SourceRepository
import ayx.viewer.player.ActivePlaybackState
import ayx.viewer.player.InAppSourceBrowser
import ayx.viewer.player.NativePlayerController
import ayx.viewer.player.NativeVideoSurface
import ayx.viewer.theme.AyXColors
import ayx.viewer.ui.components.NativePlaybackBar
import ayx.viewer.ui.components.NetworkErrorOverlay
import ayx.viewer.ui.components.RightActionRail
import ayx.viewer.ui.components.ViewerLoadingIndicator
import kotlinx.coroutines.delay

/**
 * Dedicated exact-video player for Liked items.
 * Loads strictly by permanent Room [videoId], restores its saved playback position,
 * and NEVER reads or substitutes Home feed items.
 */
@Composable
fun LikedPlayerScreen(
    videoId: String,
    settings: ViewerSettings,
    playbackState: ActivePlaybackState,
    likedVideoIds: Set<String>,
    playerController: NativePlayerController,
    onLoadLiked: suspend (String) -> LikedVideo?,
    onSaveAndStop: () -> Unit,
    onToggleLike: (LikedVideo) -> Unit,
    onLikeWebPage: (sourceId: String, originalUrl: String, title: String?) -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenOriginal: (String) -> Unit,
    onToggleFullscreen: () -> Unit,
    onSetFullscreen: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var loaded by remember(videoId) { mutableStateOf<LikedVideo?>(null) }
    var loadingRecord by remember(videoId) { mutableStateOf(true) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(videoId) {
        loadingRecord = true
        loaded = onLoadLiked(videoId)
        loadingRecord = false
    }

    DisposableEffect(videoId) {
        onDispose { onSaveAndStop() }
    }

    LaunchedEffect(controlsVisible, interactionTick, settings.dynamicControls, playbackState.isPlaying) {
        if (settings.dynamicControls && controlsVisible && playbackState.isPlaying && playbackState.errorMessage == null) {
            delay(3_200L)
            controlsVisible = false
        }
    }

    val item = loaded
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                controlsVisible = !controlsVisible
                interactionTick++
            },
    ) {
        when {
            loadingRecord -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ViewerLoadingIndicator(size = 40.dp, enabled = settings.loadingShapesOn, shapeSet = settings.loadingShapeSet)
                }
            }
            settings.isBanned -> {
                NetworkErrorOverlay(
                    message = "Access blocked by server administrator.",
                    onRetry = onBack,
                )
            }
            !settings.isUnlocked() -> {
                NetworkErrorOverlay(
                    message = "Watch timer expired or locked by server. Return to Home to unlock.",
                    onRetry = onBack,
                )
            }
            item == null -> {
                NetworkErrorOverlay(
                    message = "This saved video record could not be found.",
                    onRetry = onBack,
                )
            }
            item.mediaUrl.isNullOrBlank() -> {
                val srcName = remember(item.sourceId) { SourceRepository.nameFor(item.sourceId) }
                InAppSourceBrowser(
                    sourceId = item.sourceId,
                    sourceName = srcName,
                    initialUrl = item.originalUrl,
                    likedVideoIds = likedVideoIds,
                    allowThirdPartyCookies = settings.allowThirdPartyCookies,
                    safeBrowsingEnabled = settings.safeBrowsingEnabled,
                    bottomRailPaddingDp = 36,
                    showBackButton = true,
                    onBackClick = onBack,
                    onLikePage = onLikeWebPage,
                    onCopyUrl = onCopyUrl,
                    onOpenExternal = onOpenOriginal,
                    onFullscreenChanged = onSetFullscreen,
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                )
            }
            else -> {
                val isLiked = likedVideoIds.contains(item.videoId)
                val srcName = remember(item.sourceId) { SourceRepository.nameFor(item.sourceId) }

                NativeVideoSurface(
                    videoId = item.videoId,
                    thumbnailUrl = item.thumbnailUrl,
                    isActive = true,
                    playbackState = playbackState,
                    controller = playerController,
                    loadingShapesOn = settings.loadingShapesOn,
                    loadingShapeSet = settings.loadingShapeSet,
                    onRetry = { playerController.retry() },
                )

                // Top bar
                AnimatedVisibility(
                    visible = controlsVisible || !settings.dynamicControls,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x99000000))
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White)
                        }
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = item.title?.takeIf { it.isNotBlank() } ?: srcName,
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = srcName,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = controlsVisible || !settings.dynamicControls,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                ) {
                    RightActionRail(
                        videoId = item.videoId,
                        isLiked = isLiked,
                        onLike = { interactionTick++; onToggleLike(item) },
                        onCopyUrl = { interactionTick++; onCopyUrl(item.originalUrl) },
                        onOpenExternal = { interactionTick++; onOpenOriginal(item.originalUrl) },
                    )
                }

                AnimatedVisibility(
                    visible = controlsVisible || !settings.dynamicControls,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp),
                ) {
                    NativePlaybackBar(
                        state = playbackState,
                        onTogglePlayPause = { interactionTick++; playerController.togglePlayPause() },
                        onSeekTo = { ms -> interactionTick++; playerController.seekTo(ms) },
                        onToggleFullscreen = { interactionTick++; onToggleFullscreen() },
                        onToggleMute = { interactionTick++; playerController.toggleMute() },
                        onVolumeChange = { vol -> interactionTick++; playerController.setVolume(vol) },
                    )
                }
            }
        }
    }
}
