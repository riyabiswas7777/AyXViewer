package ayx.viewer.player

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ayx.viewer.security.UrlValidator
import ayx.viewer.theme.AyXColors

/**
 * Hardened in-app HTTPS WebView viewer for sources without a JSON/Media3 feed.
 * Security guarantees:
 * - Zero JavascriptInterface bridges exposed to web pages
 * - Zero injected scripts (does NOT alter website UI or bypass paywalls/ads/restrictions)
 * - File & content URI access strictly disabled
 * - Mixed content blocked, HTTPS-only URL navigation enforced
 * - Android Safe Browsing enabled (API 26+)
 * - Standard popup/new-tab window blocker (setSupportMultipleWindows + onCreateWindow deny)
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppSourceBrowser(
    sourceId: String,
    sourceName: String,
    initialUrl: String,
    likedVideoIds: Set<String>,
    allowThirdPartyCookies: Boolean,
    safeBrowsingEnabled: Boolean,
    bottomRailPaddingDp: Int = 96,
    showBackButton: Boolean = false,
    onBackClick: (() -> Unit)? = null,
    onLikePage: (sourceId: String, originalUrl: String, title: String?) -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenExternal: (String) -> Unit,
    onFullscreenChanged: (Boolean) -> Unit = {},
    onScrollHideNav: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnScrollHideNav by rememberUpdatedState(onScrollHideNav)

    val safeInitial = remember(initialUrl) { UrlValidator.normalizeHttpsUrl(initialUrl).orEmpty() }
    val allowedHost = remember(safeInitial) { UrlValidator.extractHost(safeInitial) }
    val latestAllowedHost by rememberUpdatedState(allowedHost)
    var currentUrl by remember(safeInitial) { mutableStateOf(safeInitial) }
    var currentTitle by remember(safeInitial) { mutableStateOf<String?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val webView = remember(context) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(AndroidColor.BLACK)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
            }
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = false
                displayZoomControls = false
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                saveFormData = false
                setGeolocationEnabled(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = false
                cacheMode = WebSettings.LOAD_DEFAULT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    this.safeBrowsingEnabled = safeBrowsingEnabled
                }
            }
            var lastTouchY = 0f
            setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> lastTouchY = ev.y
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dy = lastTouchY - ev.y
                        if (kotlin.math.abs(dy) > 22f) {
                            latestOnScrollHideNav(true)
                            lastTouchY = ev.y
                        }
                    }
                }
                false // Never consume touches — WebView receives every tap & scroll normally.
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, allowThirdPartyCookies)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val raw = request?.url?.toString() ?: return true
                    val normalized = UrlValidator.normalizeHttpsUrl(raw) ?: return true
                    // Lock navigation strictly to the selected source domain (block cross-site redirects like FOMO7).
                    val rootHost = latestAllowedHost
                    if (rootHost.isNotBlank() && !UrlValidator.isSameRootDomain(normalized, rootHost)) {
                        return true
                    }
                    return if (normalized != raw) {
                        view?.loadUrl(normalized)
                        true
                    } else {
                        false
                    }
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    loadError = null
                    url?.let { UrlValidator.normalizeHttpsUrl(it)?.let { s -> currentUrl = s } }
                    canGoBack = view?.canGoBack() == true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    url?.let { UrlValidator.normalizeHttpsUrl(it)?.let { s -> currentUrl = s } }
                    currentTitle = view?.title?.trim()?.takeIf { it.isNotBlank() }
                    canGoBack = view?.canGoBack() == true
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    url?.let { UrlValidator.normalizeHttpsUrl(it)?.let { s -> currentUrl = s } }
                    currentTitle = view?.title?.trim()?.takeIf { it.isNotBlank() }
                    canGoBack = view?.canGoBack() == true
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        loadError = error?.description?.toString().orEmpty().ifBlank { "Unable to load page" }
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: android.os.Message?,
                ): Boolean {
                    // Block unsolicited popup/new-tab windows cleanly (no script injection).
                    return false
                }

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    // Throttle recompositions to avoid jank while heavy pages load.
                    if (newProgress == 100 || newProgress == 0 || kotlin.math.abs(newProgress - loadProgress) >= 8) {
                        loadProgress = newProgress
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    currentTitle = title?.trim()?.takeIf { it.isNotBlank() }
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (customView != null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    customView = view
                    customViewCallback = callback
                    onFullscreenChanged(true)
                }

                override fun onHideCustomView() {
                    customView = null
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                    onFullscreenChanged(false)
                }
            }
        }
    }

    // Load initial URL whenever initialUrl changes (switching source card or Liked web item)
    androidx.compose.runtime.LaunchedEffect(safeInitial) {
        if (safeInitial.isNotBlank()) {
            loadError = null
            currentUrl = safeInitial
            webView.loadUrl(safeInitial)
        }
    }

    // Keep cookies/Safe Browsing synced with Settings
    androidx.compose.runtime.LaunchedEffect(allowThirdPartyCookies, safeBrowsingEnabled) {
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, allowThirdPartyCookies)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.settings.safeBrowsingEnabled = safeBrowsingEnabled
        }
    }

    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> webView.onResume()
                Lifecycle.Event.ON_PAUSE -> webView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            customView = null
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
            onFullscreenChanged(false)
            webView.stopLoading()
            webView.onPause()
            webView.removeAllViews()
            webView.destroy()
        }
    }

    BackHandler(enabled = customView != null) {
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        onFullscreenChanged(false)
    }
    BackHandler(enabled = customView == null && canGoBack) {
        webView.goBack()
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (safeInitial.isBlank()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No valid HTTPS URL", color = AyXColors.TextSecondary)
            }
        } else {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Fullscreen HTML5 video container
        customView?.let { fsView ->
            AndroidView(
                factory = {
                    FrameLayout(it).apply {
                        setBackgroundColor(AndroidColor.BLACK)
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(
                            fsView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                },
                modifier = Modifier.fillMaxSize().background(Color.Black),
            )
        }

        if (customView == null) {
            // Subtle thin loading progress line
            AnimatedVisibility(
                visible = loadProgress in 1..99 && loadError == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().height(2.5.dp),
                )
            }

            // Minimal back/source chip only for Liked web replay or when navigating deep
            if (showBackButton && onBackClick != null) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xCC111318),
                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 12.dp)) {
                        IconButton(onClick = onBackClick, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = currentTitle ?: sourceName,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }
                }
            }

            // Clean reload overlay on network/page error
            loadError?.let { err ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xDD000000))
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = AyXColors.Card,
                        border = BorderStroke(0.5.dp, AyXColors.Hairline),
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(sourceName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(err, style = MaterialTheme.typography.bodyMedium, color = AyXColors.TextSecondary)
                            Spacer(Modifier.height(2.dp))
                            Button(
                                onClick = {
                                    loadError = null
                                    webView.reload()
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            ) {
                                Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(18.dp))
                                Text("  Retry")
                            }
                        }
                    }
                }
            }
        }
    }
}
