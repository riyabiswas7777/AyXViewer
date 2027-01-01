package ayx.viewer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ayx.viewer.AyXViewerApp
import ayx.viewer.ad.ViewerBackendClient
import ayx.viewer.ad.ViewerUnlockStart
import ayx.viewer.ad.ViewerUnlockVerify
import ayx.viewer.data.models.BrowsingHistoryEntity
import ayx.viewer.data.models.DownloadEntity
import ayx.viewer.data.models.LikedVideoEntity
import ayx.viewer.data.models.VideoSource
import ayx.viewer.data.models.ViewerSettings
import ayx.viewer.data.repository.SourceRepository
import ayx.viewer.player.PlaybackMode
import ayx.viewer.player.PlayerController
import ayx.viewer.player.PlayerUiState
import ayx.viewer.security.UrlValidator
import coil.imageLoader
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AyXViewerApp
    private val container = app.container

    val playerController = PlayerController(application)

    val settings: StateFlow<ViewerSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, ViewerSettings())

    val likedVideos: StateFlow<List<LikedVideoEntity>> = container.likedRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val likedCanonicalUrls: StateFlow<Set<String>> = container.likedRepository.observeLikedKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val history: StateFlow<List<BrowsingHistoryEntity>> = container.historyRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = container.downloadRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playerState: StateFlow<PlayerUiState> = playerController.state

    private val _sourceQuery = MutableStateFlow("")
    val sourceQuery: StateFlow<String> = _sourceQuery.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage = _toastMessage.asSharedFlow()

    private var downloadPollJob: Job? = null
    private var initializedInitialSource = false

    init {
        viewModelScope.launch {
            val initial = container.settingsRepository.settings.first()
            if (!initializedInitialSource) {
                initializedInitialSource = true
                val src = SourceRepository.getById(initial.defaultSourceId)
                playerController.update {
                    it.copy(
                        sourceId = src.id,
                        sourceName = src.name,
                        currentUrl = src.url,
                        volume = initial.defaultVolume,
                        activeRequestKey = it.activeRequestKey + 1,
                    )
                }
            }
            // Resume polling if any download was already running when the app reopened.
            if (container.downloadRepository.refreshActiveProgress()) {
                startDownloadPolling()
            }
            ViewerBackendClient.syncConfigAndDevice(app, container.settingsRepository)
        }
    }

    suspend fun startAdUnlock(): ViewerUnlockStart =
        ViewerBackendClient.startUnlockSession(app, container.settingsRepository, settings.value)

    suspend fun verifyAdUnlock(sessionId: String, code: String = ""): ViewerUnlockVerify {
        val res = ViewerBackendClient.verifyUnlockSession(app, container.settingsRepository, settings.value, sessionId, code)
        if (res.verified) emitToast(res.message)
        return res
    }

    fun syncBackendNow() {
        viewModelScope.launch {
            val ok = ViewerBackendClient.syncConfigAndDevice(app, container.settingsRepository)
            emitToast(if (ok) "Synced with server" else "Server unreachable")
        }
    }

    fun clearPendingAdSession() {
        viewModelScope.launch { container.settingsRepository.setPendingSession("") }
    }

    fun confirmAge() {
        viewModelScope.launch {
            container.settingsRepository.setAgeConfirmed(true)
        }
    }

    fun resetAgeGate() {
        viewModelScope.launch {
            container.settingsRepository.setAgeConfirmed(false)
            emitToast("18+ confirmation reset")
        }
    }

    fun openSource(source: VideoSource) {
        playerController.update {
            it.copy(
                mode = PlaybackMode.WEB,
                sourceId = source.id,
                sourceName = source.name,
                currentUrl = source.url,
                pageTitle = source.name,
                errorMessage = null,
                isLoading = true,
                activeRequestKey = it.activeRequestKey + 1,
            )
        }
    }

    fun openUrl(rawUrl: String, sourceNameHint: String? = null) {
        val safeUrl = UrlValidator.normalizeHttpsUrl(rawUrl)
        if (safeUrl == null) {
            emitToast("Only valid HTTPS links are supported")
            return
        }
        val matched = SourceRepository.findForUrl(safeUrl)
        val resolvedName = sourceNameHint?.takeIf { it.isNotBlank() }
            ?: matched?.name
            ?: SourceRepository.displayNameForUrl(safeUrl)
        val mode = if (UrlValidator.isDirectVideoUrl(safeUrl)) {
            PlaybackMode.NATIVE_STREAM
        } else {
            PlaybackMode.WEB
        }
        playerController.update {
            it.copy(
                mode = mode,
                sourceId = matched?.id ?: UrlValidator.extractHost(safeUrl).ifBlank { "custom" },
                sourceName = resolvedName,
                currentUrl = safeUrl,
                pageTitle = resolvedName,
                errorMessage = null,
                isLoading = true,
                activeRequestKey = it.activeRequestKey + 1,
            )
        }
    }

    fun refreshCurrentSource() {
        playerController.reload()
    }

    fun setSourceQuery(query: String) {
        _sourceQuery.value = query
    }

    fun recordVisit(url: String, title: String, sourceId: String, sourceName: String, error: String?) {
        viewModelScope.launch {
            container.historyRepository.recordVisit(sourceId, sourceName, url, title, error)
        }
    }

    fun toggleCurrentLike() {
        val st = playerController.state.value
        val url = st.currentUrl
        if (!UrlValidator.isSafeWebUrl(url)) {
            emitToast("Open a valid video page first")
            return
        }
        viewModelScope.launch {
            val saved = container.likedRepository.toggleLike(
                originalUrl = url,
                sourceName = st.sourceName,
                title = st.pageTitle.ifBlank { st.sourceName },
                thumbnailBitmap = st.favicon,
            )
            emitToast(if (saved) "Saved to Liked" else "Removed from Liked")
        }
    }

    fun removeLiked(item: LikedVideoEntity) {
        viewModelScope.launch {
            container.likedRepository.removeById(item)
            emitToast("Removed from Liked")
        }
    }

    fun enqueueDownload(
        url: String,
        contentDisposition: String? = null,
        mimeType: String? = null,
        sourceName: String = playerController.state.value.sourceName,
    ) {
        viewModelScope.launch {
            val result = container.downloadRepository.enqueueDownload(
                url = url,
                contentDisposition = contentDisposition,
                mimeType = mimeType,
                sourceName = sourceName,
            )
            result.onSuccess {
                emitToast("Download started: ${it.fileName}")
                startDownloadPolling()
            }.onFailure { err ->
                emitToast(err.message ?: "Download failed")
            }
        }
    }

    fun openDownload(item: DownloadEntity) {
        container.downloadRepository.openDownload(item).onFailure {
            emitToast(it.message ?: "No app available to open this file")
        }
    }

    fun deleteDownload(item: DownloadEntity) {
        viewModelScope.launch {
            container.downloadRepository.deleteDownload(item)
            emitToast("Download deleted")
        }
    }

    private fun startDownloadPolling() {
        if (downloadPollJob?.isActive == true) return
        downloadPollJob = viewModelScope.launch {
            while (container.downloadRepository.refreshActiveProgress()) {
                delay(900L)
            }
        }
    }

    // Settings actions
    fun setDefaultSource(sourceId: String) = viewModelScope.launch {
        container.settingsRepository.setDefaultSource(sourceId)
        emitToast("Default source: ${SourceRepository.getById(sourceId).name}")
    }

    fun setAmoledTheme(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setAmoledTheme(enabled)
    }

    fun setPinkAccent(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setPinkAccent(enabled)
    }

    fun setPaletteId(id: String) = viewModelScope.launch {
        container.settingsRepository.setPaletteId(id)
    }

    fun setLoadingShapesOn(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setLoadingShapesOn(enabled)
    }

    fun setLoadingShapeSet(index: Int) = viewModelScope.launch {
        container.settingsRepository.setLoadingShapeSet(index)
    }

    fun setDynamicControls(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setDynamicControls(enabled)
    }

    fun setFullscreenMode(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setFullscreenMode(enabled)
        playerController.update { it.copy(isFullscreen = enabled) }
    }

    fun setAutoplay(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setAutoplay(enabled)
    }

    fun setDefaultVolume(volume: Float) = viewModelScope.launch {
        container.settingsRepository.setDefaultVolume(volume)
        playerController.setVolume(volume)
    }

    fun setPreferredQuality(quality: String) = viewModelScope.launch {
        container.settingsRepository.setPreferredQuality(quality)
    }

    fun setAllowLandscape(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setAllowLandscape(enabled)
    }

    fun setSafeBrowsing(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setSafeBrowsing(enabled)
    }

    fun setThirdPartyCookies(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setThirdPartyCookies(enabled)
    }

    fun clearHistory() = viewModelScope.launch {
        container.historyRepository.clearAll()
        emitToast("Browsing history cleared")
    }

    fun clearCache() = viewModelScope.launch {
        playerController.clearWebViewCacheAndCookies(clearCookies = false)
        app.imageLoader.diskCache?.clear()
        emitToast("Cache cleared")
    }

    fun clearThumbnails() = viewModelScope.launch {
        container.likedRepository.clearSavedThumbnails()
        app.imageLoader.memoryCache?.clear()
        emitToast("Thumbnails cleared")
    }

    fun clearBrowsingData() = viewModelScope.launch {
        playerController.clearWebViewCacheAndCookies(clearCookies = true)
        container.historyRepository.clearAll()
        emitToast("Browsing data cleared")
    }

    fun clearLikedHistory() = viewModelScope.launch {
        container.likedRepository.clearAll()
        emitToast("Liked history cleared")
    }

    fun emitToast(message: String) {
        _toastMessage.tryEmit(message)
    }

    override fun onCleared() {
        downloadPollJob?.cancel()
        playerController.release()
        super.onCleared()
    }
}
