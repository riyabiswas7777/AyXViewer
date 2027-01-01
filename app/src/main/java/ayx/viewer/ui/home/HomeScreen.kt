package ayx.viewer.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ayx.viewer.data.models.VideoMetadataEntity
import ayx.viewer.data.models.ViewerSettings
import ayx.viewer.player.ActivePlaybackState
import ayx.viewer.player.InAppSourceBrowser
import ayx.viewer.player.NativePlayerController
import ayx.viewer.player.NativeVideoSurface
import ayx.viewer.theme.AyXColors
import ayx.viewer.ui.FeedStatus
import ayx.viewer.ui.components.NativePlaybackBar
import ayx.viewer.ui.components.NetworkErrorOverlay
import ayx.viewer.ui.components.RightActionRail
import ayx.viewer.ui.components.ViewerLoadingIndicator
import kotlinx.coroutines.delay

/**
 * Pure Native Media3 Vertical Video Feed (zero WebView).
 * - One video per VerticalPager page.
 * - Single reusable ExoPlayer strictly bound to settledPage.
 * - Like state computed strictly from Room StateFlow: likedVideoIds.contains(video.videoId).
 * - Honest unsupported-source screen when a source exposes no official public API.
 */
@Composable
fun HomeScreen(
    videos: List<VideoMetadataEntity>,
    feedStatus: FeedStatus,
    settings: ViewerSettings,
    playbackState: ActivePlaybackState,
    likedVideoIds: Set<String>,
    playerController: NativePlayerController,
    onBindVideo: (current: VideoMetadataEntity, next: VideoMetadataEntity?) -> Unit,
    onLeaveHome: () -> Unit,
    onLikeVideo: (VideoMetadataEntity) -> Unit,
    onLikeWebPage: (sourceId: String, originalUrl: String, title: String?) -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenOriginal: (String) -> Unit,
    onToggleFullscreen: () -> Unit,
    onSetFullscreen: (Boolean) -> Unit,
    onScrollHideNav: (Boolean) -> Unit = {},
    onOpenAdUnlock: () -> Unit,
    onSyncBackend: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenDirectUrlSheet: () -> Unit,
    onRetrySource: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(Unit) {
        onDispose { onLeaveHome() }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Sleep directly until server expiry (max 60s chunk) instead of recomposing WebView every 1 second!
    LaunchedEffect(settings.unlockedUntilMs, settings.serverTimeOffsetMs, settings.adEnabled, settings.backendForceLock, settings.isBanned) {
        while (settings.isUnlocked(nowMs) && settings.adEnabled) {
            val remain = settings.unlockedUntilMs - settings.effectiveNowMs(nowMs)
            if (remain <= 0L) break
            delay(remain.coerceAtMost(60_000L).coerceAtLeast(1_000L))
            nowMs = System.currentTimeMillis()
        }
        nowMs = System.currentTimeMillis()
    }
    val backendBlocked = settings.isBanned
    val timerLocked = !settings.isUnlocked(nowMs)
    LaunchedEffect(backendBlocked, timerLocked) {
        if (backendBlocked || timerLocked) {
            onLeaveHome()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            backendBlocked -> {
                BackendGateCard(
                    blocked = true,
                    title = "Access Blocked",
                    message = "This device has been blocked by the server administrator. Tap Refresh if your access has been restored.",
                    primaryLabel = "Refresh Status",
                    onPrimary = onSyncBackend,
                    onRefresh = onSyncBackend,
                )
            }

            timerLocked -> {
                BackendGateCard(
                    blocked = false,
                    title = if (settings.backendForceLock) "Locked by Server" else "Watch Time Expired",
                    message = if (settings.backendForceLock) {
                        "Playback is temporarily locked from the admin panel. Sync status or complete verification to continue."
                    } else {
                        "Your server watch timer has ended. Watch the ${settings.stepDurations.size}-step verification ads to add +${ViewerSettings.formatMinutes(settings.unlockMinutes)}."
                    },
                    primaryLabel = "Watch Ads to Unlock",
                    onPrimary = onOpenAdUnlock,
                    onRefresh = onSyncBackend,
                )
            }

            videos.isNotEmpty() -> {
                val pagerState = rememberPagerState(pageCount = { videos.size })
                var controlsVisible by remember { mutableStateOf(true) }
                var interactionTick by remember { mutableIntStateOf(0) }

                LaunchedEffect(pagerState.settledPage, videos) {
                    val idx = pagerState.settledPage.coerceIn(0, videos.lastIndex)
                    val cur = videos[idx]
                    val next = videos.getOrNull(idx + 1)
                    controlsVisible = true
                    onBindVideo(cur, next)
                }

                LaunchedEffect(controlsVisible, interactionTick, settings.dynamicControls, playbackState.isPlaying) {
                    if (settings.dynamicControls && controlsVisible && playbackState.isPlaying && playbackState.errorMessage == null) {
                        delay(3_200L)
                        controlsVisible = false
                    }
                }

                VerticalPager(
                    state = pagerState,
                    key = { idx -> videos[idx].videoId },
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val video = videos[page]
                    val isActive = pagerState.settledPage == page
                    val isLiked = likedVideoIds.contains(video.videoId)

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
                            videoId = video.videoId,
                            thumbnailUrl = video.thumbnailUrl,
                            isActive = isActive,
                            playbackState = playbackState,
                            controller = playerController,
                            loadingShapesOn = settings.loadingShapesOn,
                            loadingShapeSet = settings.loadingShapeSet,
                            onRetry = { playerController.retry() },
                        )

                        // Minimal native video metadata (bottom-left)
                        AnimatedVisibility(
                            visible = controlsVisible || !settings.dynamicControls,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 16.dp, end = 80.dp, bottom = if (playbackState.isFullscreen || settings.fullscreenMode) 96.dp else 174.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0x99111318),
                                ) {
                                    Text(
                                        text = video.sourceName,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                if (!video.title.isNullOrBlank()) {
                                    Text(
                                        text = video.title,
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        // Right-side Like / Copy URL / Open Original controls scoped strictly to video.videoId
                        AnimatedVisibility(
                            visible = controlsVisible || !settings.dynamicControls,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 12.dp),
                        ) {
                            RightActionRail(
                                videoId = video.videoId,
                                isLiked = isLiked,
                                onLike = { interactionTick++; onLikeVideo(video) },
                                onCopyUrl = { interactionTick++; onCopyUrl(video.originalUrl) },
                                onOpenExternal = { interactionTick++; onOpenOriginal(video.originalUrl) },
                            )
                        }
                    }
                }

                // Bottom native playback controls bar
                AnimatedVisibility(
                    visible = controlsVisible || !settings.dynamicControls,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (playbackState.isFullscreen || settings.fullscreenMode) 16.dp else 94.dp),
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

            feedStatus is FeedStatus.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ViewerLoadingIndicator(
                        size = 42.dp,
                        enabled = settings.loadingShapesOn,
                        shapeSet = settings.loadingShapeSet,
                    )
                }
            }

            feedStatus is FeedStatus.Error -> {
                NetworkErrorOverlay(
                    message = "${feedStatus.sourceName}: ${feedStatus.message}",
                    onRetry = onRetrySource,
                )
            }

            feedStatus is FeedStatus.Unsupported && feedStatus.baseUrl.isNotBlank() -> {
                InAppSourceBrowser(
                    sourceId = feedStatus.sourceId,
                    sourceName = feedStatus.sourceName,
                    initialUrl = feedStatus.baseUrl,
                    likedVideoIds = likedVideoIds,
                    allowThirdPartyCookies = settings.allowThirdPartyCookies,
                    safeBrowsingEnabled = settings.safeBrowsingEnabled,
                    bottomRailPaddingDp = 104,
                    onLikePage = onLikeWebPage,
                    onCopyUrl = onCopyUrl,
                    onOpenExternal = onOpenOriginal,
                    onFullscreenChanged = onSetFullscreen,
                    onScrollHideNav = onScrollHideNav,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            feedStatus is FeedStatus.Unsupported -> {
                UnsupportedSourceCard(
                    sourceName = feedStatus.sourceName,
                    reason = feedStatus.reason,
                    baseUrl = feedStatus.baseUrl,
                    onConfigureSources = onOpenSources,
                    onPlayDirectUrl = onOpenDirectUrlSheet,
                    onOpenOriginal = onOpenOriginal,
                )
            }

            else -> {
                UnsupportedSourceCard(
                    sourceName = "No Videos Loaded",
                    reason = "Configure an official HTTPS feed endpoint in Sources or add a direct HTTPS video URL (.mp4, .m3u8, .webm) to start native playback.",
                    baseUrl = "",
                    onConfigureSources = onOpenSources,
                    onPlayDirectUrl = onOpenDirectUrlSheet,
                    onOpenOriginal = onOpenOriginal,
                )
            }
        }
    }
}

@Composable
private fun UnsupportedSourceCard(
    sourceName: String,
    reason: String,
    baseUrl: String,
    onConfigureSources: () -> Unit,
    onPlayDirectUrl: () -> Unit,
    onOpenOriginal: (String) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AyXColors.Card,
            border = BorderStroke(0.5.dp, AyXColors.Hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(accent.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.VideocamOff, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                }
                Text(
                    text = sourceName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onPlayDirectUrl,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = if (accent == Color.White) Color(0xFF0A0D10) else Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    Icon(Icons.Outlined.PlayCircle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Play Direct HTTPS Video", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onConfigureSources,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, AyXColors.Hairline),
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                ) {
                    Icon(Icons.Outlined.GridView, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Configure Source Feed URL", color = Color.White)
                }
                if (baseUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = { onOpenOriginal(baseUrl) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, AyXColors.Hairline),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = AyXColors.TextSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Original Source", color = AyXColors.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun BackendGateCard(
    blocked: Boolean,
    title: String,
    message: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    onRefresh: () -> Unit,
) {
    val accent = if (blocked) AyXColors.Error else MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AyXColors.Card,
            border = BorderStroke(0.5.dp, AyXColors.Hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(accent.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (blocked) Icons.Filled.Block else Icons.Filled.LockOpen,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = AyXColors.TextSecondary)
                Button(
                    onClick = onPrimary,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = if (accent == Color.White) Color(0xFF0A0D10) else Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text(primaryLabel, fontWeight = FontWeight.Bold)
                }
                if (!blocked) {
                    OutlinedButton(
                        onClick = onRefresh,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, AyXColors.Hairline),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Icon(Icons.Outlined.Refresh, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Refresh Status", color = Color.White)
                    }
                }
            }
        }
    }
}
