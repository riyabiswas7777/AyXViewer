package ayx.viewer

import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import ayx.viewer.ad.ViewerBackendClient
import ayx.viewer.navigation.AyXTab
import ayx.viewer.security.UrlValidator
import ayx.viewer.theme.AyXColors
import ayx.viewer.theme.AyXViewerTheme
import ayx.viewer.ui.MainViewModel
import ayx.viewer.ui.components.AdUnlockDialog
import ayx.viewer.ui.components.AgeGateScreen
import ayx.viewer.ui.components.AmoledBottomBar
import ayx.viewer.ui.components.AyXViewerSplash
import ayx.viewer.ui.components.SearchSheet
import ayx.viewer.ui.components.UpdateDialog
import ayx.viewer.ui.home.HomeScreen
import ayx.viewer.ui.settings.SettingsScreen
import ayx.viewer.ui.sources.SourcesScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        ViewerBackendClient.ensureChannel(applicationContext)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        handleDeepLink(intent)

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val sources by viewModel.sources.collectAsStateWithLifecycle()
            val feedVideos by viewModel.feedVideos.collectAsStateWithLifecycle()
            val feedStatus by viewModel.feedStatus.collectAsStateWithLifecycle()
            val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
            val likedVideoIds by viewModel.likedVideoIds.collectAsStateWithLifecycle()
            val activeSourceId by viewModel.activeSourceId.collectAsStateWithLifecycle()
            val sourceQuery by viewModel.sourceQuery.collectAsStateWithLifecycle()

            var showSplash by remember { mutableStateOf(true) }
            var showAdUnlock by remember { mutableStateOf(false) }
            var showSearch by remember { mutableStateOf(false) }

            LaunchedEffect(settings.allowLandscape, playbackState.isFullscreen, settings.fullscreenMode) {
                requestedOrientation = if (settings.allowLandscape || playbackState.isFullscreen) {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
                val ctrl = WindowCompat.getInsetsController(window, window.decorView)
                if (playbackState.isFullscreen || settings.fullscreenMode) {
                    ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    ctrl.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    ctrl.show(WindowInsetsCompat.Type.systemBars())
                }
            }

            AyXViewerTheme(
                amoledTheme = settings.amoledTheme,
                pinkAccent = settings.pinkAccent,
                paletteId = settings.paletteId,
            ) {
                val accent = MaterialTheme.colorScheme.primary
                Box(Modifier.fillMaxSize().background(Color(0xFF000000))) {
                    if (!settings.ageConfirmed) {
                        AgeGateScreen(
                            onConfirm = { viewModel.confirmAge() },
                            onExit = { finish() },
                        )
                    } else {
                        var currentTab by rememberSaveable { mutableStateOf(AyXTab.HOME) }
                        var navBarVisible by remember { mutableStateOf(true) }
                        var navRevealTick by remember { mutableStateOf(0) }
                        val currentRoute = currentTab.route
                        val snackbarHostState = remember { SnackbarHostState() }
                        val clipboard = LocalClipboardManager.current

                        // On HOME, auto-hide the bottom navigation pill after 3 seconds idle so it never blocks site controls.
                        LaunchedEffect(currentTab, navBarVisible, navRevealTick) {
                            if (currentTab == AyXTab.HOME && navBarVisible) {
                                kotlinx.coroutines.delay(3_000L)
                                navBarVisible = false
                            } else if (currentTab != AyXTab.HOME) {
                                navBarVisible = true
                            }
                        }

                        LaunchedEffect(Unit) {
                            viewModel.toastMessage.collect { msg ->
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                            }
                        }

                        fun selectTab(tab: AyXTab) {
                            if (tab != AyXTab.HOME && playbackState.isFullscreen) {
                                viewModel.playerController.setFullscreen(false)
                            }
                            currentTab = tab
                            navBarVisible = true
                            navRevealTick++
                        }

                        BackHandler(enabled = currentTab == AyXTab.HOME && playbackState.isFullscreen) {
                            viewModel.playerController.setFullscreen(false)
                        }
                        BackHandler(enabled = currentTab != AyXTab.HOME) {
                            currentTab = AyXTab.HOME
                        }

                        fun openInExternalBrowser(url: String) {
                            val safe = UrlValidator.normalizeHttpsUrl(url)
                            if (safe == null) {
                                viewModel.emitToast("Invalid URL")
                                return
                            }
                            runCatching {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safe)))
                            }.onFailure {
                                viewModel.emitToast("No browser available")
                            }
                        }

                        val headerTitle = when (currentTab) {
                            AyXTab.SOURCES -> "Sources"
                            AyXTab.SETTINGS -> "Settings"
                            else -> "Reels Po*N"
                        }

                        val hideChrome = currentTab == AyXTab.HOME && (playbackState.isFullscreen || settings.fullscreenMode)

                        var sheetEntered by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { sheetEntered = true }
                        val sheetOffsetY by animateDpAsState(if (sheetEntered) 0.dp else 18.dp, spring(0.84f, 340f), label = "sheetY")
                        val sheetAlpha by animateFloatAsState(if (sheetEntered) 1f else 0f, tween(240), label = "sheetA")

                        Box(Modifier.fillMaxSize().background(Color(0xFF000000))) {
                            Column(Modifier.fillMaxSize()) {
                                AnimatedVisibility(visible = !hideChrome, enter = fadeIn(tween(180)), exit = fadeOut(tween(140))) {
                                    val leftSrc = remember { MutableInteractionSource() }
                                    val leftPressed by leftSrc.collectIsPressedAsState()
                                    val leftScale by animateFloatAsState(if (leftPressed) 0.90f else 1f, spring(0.72f, 520f), label = "hdrL")
                                    val rightSrc = remember { MutableInteractionSource() }
                                    val rightPressed by rightSrc.collectIsPressedAsState()
                                    val rightScale by animateFloatAsState(if (rightPressed) 0.90f else 1f, spring(0.72f, 520f), label = "hdrR")

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF000000))
                                            .statusBarsPadding()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            onClick = {
                                                selectTab(if (currentTab == AyXTab.SOURCES) AyXTab.HOME else AyXTab.SOURCES)
                                            },
                                            interactionSource = leftSrc,
                                            shape = CircleShape,
                                            color = if (currentTab == AyXTab.SOURCES) accent.copy(alpha = 0.22f) else Color(0xFF171A20),
                                            border = BorderStroke(
                                                1.dp,
                                                if (currentTab == AyXTab.SOURCES) accent else Color.White.copy(alpha = 0.12f),
                                            ),
                                            modifier = Modifier.size(44.dp).graphicsLayer { scaleX = leftScale; scaleY = leftScale },
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.GridView,
                                                    contentDescription = "Sources",
                                                    tint = if (currentTab == AyXTab.SOURCES) accent else Color.White,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 10.dp)
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(22.dp))
                                                .background(Color(0xFF14171D))
                                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            AnimatedContent(
                                                targetState = headerTitle,
                                                transitionSpec = {
                                                    (fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.92f)) togetherWith
                                                        (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.95f)) using
                                                        SizeTransform(clip = false)
                                                },
                                                label = "hdrTitle",
                                            ) { t ->
                                                Text(t, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        Surface(
                                            onClick = {
                                                if (currentRoute == AyXTab.HOME.route && settings.isUnlocked()) showSearch = true
                                                else showAdUnlock = true
                                            },
                                            interactionSource = rightSrc,
                                            shape = CircleShape,
                                            color = Color(0xFF171A20),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
                                            modifier = Modifier.size(44.dp).graphicsLayer { scaleX = rightScale; scaleY = rightScale },
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (currentRoute == AyXTab.HOME.route && settings.isUnlocked()) Icons.Outlined.Search else Icons.Filled.LockOpen,
                                                    contentDescription = "Action",
                                                    tint = if (settings.isUnlocked()) Color.White else accent,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                // Avoid rounded-corner clip + permanent alpha graphicsLayer over live GPU WebView on HOME (eliminates lag).
                                val topRadius = if (hideChrome || currentTab == AyXTab.HOME) 0.dp else 32.dp
                                val sheetLayerMod = if (sheetAlpha < 0.999f) {
                                    Modifier.graphicsLayer {
                                        translationY = sheetOffsetY.toPx()
                                        alpha = sheetAlpha
                                    }
                                } else {
                                    Modifier
                                }
                                Surface(
                                    shape = RoundedCornerShape(topStart = topRadius, topEnd = topRadius),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .then(sheetLayerMod),
                                ) {
                                    val ease = remember { CubicBezierEasing(0.18f, 0.90f, 0.20f, 1f) }
                                    AnimatedContent(
                                        targetState = currentTab,
                                        transitionSpec = {
                                            (fadeIn(tween(180, easing = ease)) + scaleIn(tween(200, easing = ease), initialScale = 0.985f)) togetherWith
                                                fadeOut(tween(120, easing = ease))
                                        },
                                        label = "mainTab",
                                    ) { tab ->
                                        when (tab) {
                                            AyXTab.SOURCES -> {
                                                SourcesScreen(
                                                    sources = sources,
                                                    query = sourceQuery,
                                                    activeSourceId = activeSourceId,
                                                    defaultSourceId = settings.defaultSourceId,
                                                    onQueryChange = viewModel::setSourceQuery,
                                                    onOpenSource = { srcId ->
                                                        viewModel.selectSource(srcId, forceRefresh = true)
                                                        selectTab(AyXTab.HOME)
                                                    },
                                                    onRefreshCurrent = {
                                                        viewModel.selectSource(activeSourceId, forceRefresh = true)
                                                        selectTab(AyXTab.HOME)
                                                    },
                                                    onSetDefault = viewModel::setDefaultSource,
                                                )
                                            }
                                            AyXTab.SETTINGS -> {
                                                SettingsScreen(
                                                    settings = settings,
                                                    sources = sources,
                                                    onOpenAdUnlock = { showAdUnlock = true },
                                                    onSyncBackend = viewModel::syncBackendNow,
                                                    onCheckUpdates = {
                                                        viewModel.checkForUpdatesNow(BuildConfig.VERSION_CODE)
                                                    },
                                                    onSetDefaultSource = viewModel::setDefaultSource,
                                                    onClearHistory = viewModel::clearHistory,
                                                    onClearCache = viewModel::clearCache,
                                                    onClearThumbnails = viewModel::clearThumbnails,
                                                    onSetAmoledTheme = viewModel::setAmoledTheme,
                                                    onSetPinkAccent = viewModel::setPinkAccent,
                                                    onSetPaletteId = viewModel::setPaletteId,
                                                    onSetLoadingShapesOn = viewModel::setLoadingShapesOn,
                                                    onSetLoadingShapeSet = viewModel::setLoadingShapeSet,
                                                    onSetDynamicControls = viewModel::setDynamicControls,
                                                    onSetFullscreenMode = viewModel::setFullscreenMode,
                                                    onSetAutoplay = viewModel::setAutoplay,
                                                    onSetDefaultVolume = viewModel::setDefaultVolume,
                                                    onSetPreferredQuality = viewModel::setPreferredQuality,
                                                    onSetAllowLandscape = viewModel::setAllowLandscape,
                                                    onClearLikedHistory = viewModel::clearLikedHistory,
                                                    onResetAgeGate = viewModel::resetAgeGate,
                                                )
                                            }
                                            AyXTab.HOME -> {
                                                HomeScreen(
                                                    videos = feedVideos,
                                                    feedStatus = feedStatus,
                                                    settings = settings,
                                                    playbackState = playbackState,
                                                    likedVideoIds = likedVideoIds,
                                                    playerController = viewModel.playerController,
                                                    onBindVideo = viewModel::bindFeedVideo,
                                                    onLeaveHome = viewModel::stopActivePlayer,
                                                    onLikeVideo = viewModel::toggleLike,
                                                    onLikeWebPage = viewModel::toggleLikeWebPage,
                                                    onCopyUrl = { url ->
                                                        val safe = UrlValidator.normalizeHttpsUrl(url)
                                                        if (safe != null) {
                                                            clipboard.setText(AnnotatedString(safe))
                                                            viewModel.emitToast("URL copied")
                                                        }
                                                    },
                                                    onOpenOriginal = ::openInExternalBrowser,
                                                    onToggleFullscreen = {
                                                        viewModel.playerController.setFullscreen(!playbackState.isFullscreen)
                                                    },
                                                    onSetFullscreen = { viewModel.playerController.setFullscreen(it) },
                                                    onScrollHideNav = { hide -> if (hide && navBarVisible) navBarVisible = false },
                                                    onOpenAdUnlock = { showAdUnlock = true },
                                                    onSyncBackend = viewModel::syncBackendNow,
                                                    onOpenSources = { selectTab(AyXTab.SOURCES) },
                                                    onOpenDirectUrlSheet = { showSearch = true },
                                                    onRetrySource = { viewModel.selectSource(activeSourceId, forceRefresh = true) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val showBottomBar = !hideChrome && (currentTab != AyXTab.HOME || navBarVisible)
                            AnimatedVisibility(
                                visible = showBottomBar,
                                enter = slideInVertically(tween(220)) { it + 48 } + fadeIn(tween(180)),
                                exit = slideOutVertically(tween(200)) { it + 48 } + fadeOut(tween(150)),
                                modifier = Modifier.align(Alignment.BottomCenter),
                            ) {
                                AmoledBottomBar(
                                    currentRoute = currentRoute,
                                    onSelect = { tab -> selectTab(tab) },
                                )
                            }

                            // Subtle center-bottom handle when auto-hidden on HOME (keeps left avatar & right mute clear).
                            AnimatedVisibility(
                                visible = !hideChrome && currentTab == AyXTab.HOME && !navBarVisible,
                                enter = fadeIn(tween(200)),
                                exit = fadeOut(tween(120)),
                                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(22.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            navBarVisible = true
                                            navRevealTick++
                                        },
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(42.dp)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.58f)),
                                    )
                                }
                            }

                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (hideChrome) 18.dp else 86.dp),
                            ) { data ->
                                Snackbar(
                                    snackbarData = data,
                                    containerColor = AyXColors.CardElevated,
                                    contentColor = Color.White,
                                    shape = RoundedCornerShape(14.dp),
                                )
                            }
                        }

                        if (showSearch) {
                            SearchSheet(
                                sources = sources,
                                onDismiss = { showSearch = false },
                                onSelectSource = { srcId ->
                                    viewModel.selectSource(srcId, forceRefresh = true)
                                    selectTab(AyXTab.HOME)
                                },
                                onPlayDirectUrl = { url ->
                                    viewModel.addAndPlayDirectVideo(url)
                                    selectTab(AyXTab.HOME)
                                },
                            )
                        }
                        if (showAdUnlock) {
                            AdUnlockDialog(
                                settings = settings,
                                onStartSession = { viewModel.startAdUnlock() },
                                onVerifySession = { sid -> viewModel.verifyAdUnlock(sid) },
                                onClearPending = { viewModel.clearPendingAdSession() },
                                onDismiss = { showAdUnlock = false },
                            )
                        }
                        if (!showSplash && settings.hasUpdateAvailable(BuildConfig.VERSION_CODE)) {
                            UpdateDialog(settings = settings)
                        }
                    }

                    if (showSplash) {
                        AyXViewerSplash(accent = accent) { showSplash = false }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    override fun onPause() {
        viewModel.pauseActivePlayer()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        viewModel.resumeActivePlayer()
        val sid = viewModel.settings.value.pendingSessionId
        if (sid.isNotBlank()) {
            lifecycleScope.launch { viewModel.verifyAdUnlock(sid) }
        }
        viewModel.syncBackendOnResume()
    }

    private fun handleDeepLink(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (data.scheme == "ayxviewer" && data.host == "unlock") {
            val sid = data.getQueryParameter("sid").orEmpty().ifBlank { viewModel.settings.value.pendingSessionId }
            val code = data.getQueryParameter("code").orEmpty()
            if (sid.isNotBlank()) {
                lifecycleScope.launch { viewModel.verifyAdUnlock(sid, code) }
            }
        }
    }
}
