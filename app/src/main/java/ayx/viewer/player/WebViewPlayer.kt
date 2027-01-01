package ayx.viewer.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import ayx.viewer.data.repository.SourceRepository
import ayx.viewer.security.UrlValidator
import ayx.viewer.theme.AyXColors

/**
 * Hardened Android WebView surface for lawful third-party video sites.
 *
 * Security & policy guarantees:
 * - Zero script injection, zero bypass of paywalls/ads/auth/access controls.
 * - Safe Browsing enabled when supported.
 * - Zero addJavascriptInterface bridges.
 * - File & content URI access disabled; mixed content blocked.
 * - HTTPS-only URL scheme validation inside shouldOverrideUrlLoading.
 * - Handles fullscreen HTML5 video via WebChromeClient.onShowCustomView.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewPlayerSurface(
    targetUrl: String,
    requestKey: Int,
    safeBrowsingEnabled: Boolean,
    allowThirdPartyCookies: Boolean,
    controller: PlayerController,
    onPageVisited: (url: String, title: String, sourceId: String, sourceName: String, error: String?) -> Unit,
    onDownloadRequested: (url: String, contentDisposition: String?, mimeType: String?, sourceName: String) -> Unit,
    onDirectStreamRequested: (String) -> Unit,
    onFullscreenCustomView: (View?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val existingRef = controller.webViewRef
    var lastLoadedKey by remember {
        mutableStateOf(if (existingRef != null && !existingRef.url.isNullOrBlank()) requestKey else -1)
    }
    var lastLoadedUrl by remember {
        mutableStateOf(existingRef?.url.orEmpty())
    }

    val webView = remember(context) {
        val reused = controller.webViewRef
        if (reused != null) {
            (reused.parent as? ViewGroup)?.removeView(reused)
            reused
        } else {
            createHardenedWebView(
                context = context,
                safeBrowsingEnabled = safeBrowsingEnabled,
                allowThirdPartyCookies = allowThirdPartyCookies,
                controller = controller,
                onPageVisited = onPageVisited,
                onDownloadRequested = onDownloadRequested,
                onDirectStreamRequested = onDirectStreamRequested,
                onFullscreenCustomView = onFullscreenCustomView,
            ).also { controller.webViewRef = it }
        }
    }

    // Apply privacy toggles cleanly without recreating WebView.
    LaunchedEffect(safeBrowsingEnabled, allowThirdPartyCookies) {
        applySecuritySettings(webView, safeBrowsingEnabled, allowThirdPartyCookies)
    }

    // Load only when the user actually selects a new URL / explicit refresh key.
    LaunchedEffect(targetUrl, requestKey) {
        val safeUrl = UrlValidator.normalizeHttpsUrl(targetUrl) ?: return@LaunchedEffect
        val alreadyOnUrl = UrlValidator.canonicalKey(safeUrl) == UrlValidator.canonicalKey(lastLoadedUrl)
        if (requestKey != lastLoadedKey || !alreadyOnUrl) {
            lastLoadedKey = requestKey
            lastLoadedUrl = safeUrl
            val src = SourceRepository.findForUrl(safeUrl)
            controller.update {
                it.copy(
                    currentUrl = safeUrl,
                    sourceId = src?.id ?: it.sourceId,
                    sourceName = src?.name ?: SourceRepository.displayNameForUrl(safeUrl),
                    isLoading = true,
                    progress = 5,
                    errorMessage = null,
                )
            }
            webView.loadUrl(safeUrl)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            // Keep WebView alive while switching tabs; pause rendering and detach cleanly.
            webView.onPause()
            (webView.parent as? ViewGroup)?.removeView(webView)
        }
    }

    Box(modifier = modifier.fillMaxSize().background(AyXColors.Background)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { webView },
            update = { view ->
                view.onResume()
            },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createHardenedWebView(
    context: Context,
    safeBrowsingEnabled: Boolean,
    allowThirdPartyCookies: Boolean,
    controller: PlayerController,
    onPageVisited: (url: String, title: String, sourceId: String, sourceName: String, error: String?) -> Unit,
    onDownloadRequested: (url: String, contentDisposition: String?, mimeType: String?, sourceName: String) -> Unit,
    onDirectStreamRequested: (String) -> Unit,
    onFullscreenCustomView: (View?) -> Unit,
): WebView {
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setBackgroundColor(Color.BLACK)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled.let { this.safeBrowsingEnabled = it }
            }
        }

        applySecuritySettings(this, safeBrowsingEnabled, allowThirdPartyCookies)

        setDownloadListener { url, _, contentDisposition, mimeType, _ ->
            if (UrlValidator.isSafeWebUrl(url)) {
                val srcName = SourceRepository.displayNameForUrl(url)
                onDownloadRequested(url, contentDisposition, mimeType, srcName)
            }
        }

        webViewClient = object : WebViewClient() {

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val raw = request?.url?.toString() ?: return true
                // Allow only valid HTTPS web URLs; upgrade http:// cleanly; block other schemes.
                val safe = UrlValidator.normalizeHttpsUrl(raw) ?: return true
                if (UrlValidator.isDirectVideoUrl(safe) && request.isForMainFrame) {
                    onDirectStreamRequested(safe)
                    return true
                }
                if (safe != raw && request.isForMainFrame) {
                    view?.loadUrl(safe)
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                val safe = url?.let { UrlValidator.normalizeHttpsUrl(it) } ?: url.orEmpty()
                val src = SourceRepository.findForUrl(safe)
                controller.update {
                    it.copy(
                        currentUrl = safe.ifBlank { it.currentUrl },
                        sourceId = src?.id ?: it.sourceId,
                        sourceName = src?.name ?: SourceRepository.displayNameForUrl(safe),
                        isLoading = true,
                        errorMessage = null,
                        canGoBack = view?.canGoBack() == true,
                        canGoForward = view?.canGoForward() == true,
                        favicon = favicon ?: it.favicon,
                    )
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val current = url?.let { UrlValidator.normalizeHttpsUrl(it) } ?: controller.state.value.currentUrl
                val title = view?.title.orEmpty()
                val src = SourceRepository.findForUrl(current)
                val srcId = src?.id ?: UrlValidator.extractHost(current).ifBlank { "custom" }
                val srcName = src?.name ?: SourceRepository.displayNameForUrl(current)
                controller.update {
                    it.copy(
                        currentUrl = current,
                        pageTitle = title.ifBlank { srcName },
                        sourceId = srcId,
                        sourceName = srcName,
                        isLoading = false,
                        progress = 100,
                        canGoBack = view?.canGoBack() == true,
                        canGoForward = view?.canGoForward() == true,
                        favicon = view?.favicon ?: it.favicon,
                    )
                }
                if (current.isNotBlank()) {
                    onPageVisited(current, title.ifBlank { srcName }, srcId, srcName, null)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    val desc = error?.description?.toString()?.ifBlank { null }
                        ?: "Network error while loading this source."
                    val current = request.url?.toString() ?: controller.state.value.currentUrl
                    val src = SourceRepository.findForUrl(current)
                    val srcId = src?.id ?: UrlValidator.extractHost(current).ifBlank { "custom" }
                    val srcName = src?.name ?: SourceRepository.displayNameForUrl(current)
                    controller.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = desc,
                            canGoBack = view?.canGoBack() == true,
                            canGoForward = view?.canGoForward() == true,
                        )
                    }
                    onPageVisited(current, controller.state.value.pageTitle, srcId, srcName, desc)
                }
            }
        }

        webChromeClient = object : WebChromeClient() {
            private var customView: View? = null
            private var customCallback: CustomViewCallback? = null

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                controller.update {
                    it.copy(
                        progress = newProgress.coerceIn(0, 100),
                        isLoading = newProgress < 100,
                    )
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    controller.update { it.copy(pageTitle = title.trim()) }
                }
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                if (icon != null) {
                    controller.update { it.copy(favicon = icon) }
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customCallback = callback
                controller.update { it.copy(isFullscreen = true) }
                onFullscreenCustomView(view)
            }

            override fun onHideCustomView() {
                if (customView == null) return
                customView = null
                customCallback?.onCustomViewHidden()
                customCallback = null
                controller.update { it.copy(isFullscreen = false) }
                onFullscreenCustomView(null)
            }
        }
    }
}

private fun applySecuritySettings(
    webView: WebView,
    safeBrowsingEnabled: Boolean,
    allowThirdPartyCookies: Boolean,
) {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
        WebSettingsCompat.setSafeBrowsingEnabled(webView.settings, safeBrowsingEnabled)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        webView.settings.safeBrowsingEnabled = safeBrowsingEnabled
    }
    runCatching {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(webView, allowThirdPartyCookies)
    }
}
