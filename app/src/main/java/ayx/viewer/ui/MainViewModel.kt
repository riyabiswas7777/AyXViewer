package ayx.viewer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ayx.viewer.AyXViewerApp
import ayx.viewer.ad.ViewerBackendClient
import ayx.viewer.ad.ViewerUnlockStart
import ayx.viewer.ad.ViewerUnlockVerify
import ayx.viewer.data.models.DownloadEntity
import ayx.viewer.data.models.LikedVideo
import ayx.viewer.data.models.PlaybackHistoryEntity
import ayx.viewer.data.models.SourceConfigEntity
import ayx.viewer.data.models.VideoIdGenerator
import ayx.viewer.data.models.VideoMetadataEntity
import ayx.viewer.data.models.ViewerSettings
import ayx.viewer.data.repository.SourceRepository
import ayx.viewer.data.sources.SourceFetchResult
import ayx.viewer.data.sources.adapters.SourceAdapterRegistry
import ayx.viewer.player.ActivePlaybackState
import ayx.viewer.player.MediaCacheProvider
import ayx.viewer.player.NativePlayerController
import ayx.viewer.security.UrlValidator
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class FeedStatus {
    data object Idle : FeedStatus()
    data object Loading : FeedStatus()
    data class Ready(val count: Int) : FeedStatus()
    data class Unsupported(val sourceId: String, val sourceName: String, val baseUrl: String, val reason: String) : FeedStatus()
    data class Error(val sourceId: String, val sourceName: String, val message: String) : FeedStatus()
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AyXViewerApp
    private val container = app.container

    val playerController = NativePlayerController(application)
    val playbackState: StateFlow<ActivePlaybackState> = playerController.state

    val settings: StateFlow<ViewerSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, ViewerSettings())

    val sources: StateFlow<List<SourceConfigEntity>> = container.sourceRepository.observeSources()
        .stateIn(viewModelScope, SharingStarted.Eagerly, container.sourceRepository.allStaticConfigs)

    val likedVideos: StateFlow<List<LikedVideo>> = container.likedRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val likedVideoIds: StateFlow<Set<String>> = container.likedRepository.observeLikedIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val playbackHistory: StateFlow<List<PlaybackHistoryEntity>> =
        container.playbackHistoryRepository.observeRecent()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = container.downloadRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _activeSourceId = MutableStateFlow("tik_porn")
    val activeSourceId: StateFlow<String> = _activeSourceId.asStateFlow()

    val feedVideos: StateFlow<List<VideoMetadataEntity>> = _activeSourceId
        .flatMapLatest { id -> container.videoRepository.observeVideosForSource(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _feedStatus = MutableStateFlow<FeedStatus>(FeedStatus.Idle)
    val feedStatus: StateFlow<FeedStatus> = _feedStatus.asStateFlow()

    private val _sourceQuery = MutableStateFlow("")
    val sourceQuery: StateFlow<String> = _sourceQuery.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage = _toastMessage.asSharedFlow()

    private var downloadPollJob: Job? = null
    private var prefetchJob: Job? = null
    private var posPollJob: Job? = null
    private var lastResumeSyncMs: Long = 0L
    private var currentActiveMeta: VideoMetadataEntity? = null
    private var currentActiveLiked: LikedVideo? = null

    init {
        viewModelScope.launch {
            container.sourceRepository.ensureSeeded()
            val initial = container.settingsRepository.settings.first()
            _activeSourceId.value = initial.defaultSourceId
            loadSourceFeed(initial.defaultSourceId)
            if (container.downloadRepository.refreshActiveProgress()) {
                startDownloadPolling()
            }
            ViewerBackendClient.syncConfigAndDevice(app, container.settingsRepository)
        }
        startPositionPolling()
    }

    private fun startPositionPolling() {
        posPollJob?.cancel()
        posPollJob = viewModelScope.launch {
            while (true) {
                val st = playerController.state.value
                if (st.boundVideoId != null && st.isPlaying) {
                    playerController.pollPosition()
                }
                delay(400L)
            }
        }
    }

    fun selectSource(sourceId: String, forceRefresh: Boolean = false) {
        if (!forceRefresh && _activeSourceId.value == sourceId && _feedStatus.value !is FeedStatus.Idle) {
            return
        }
        saveCurrentPlaybackProgress()
        currentActiveMeta = null
        playerController.stopAndUnbind()
        _activeSourceId.value = sourceId
        viewModelScope.launch { loadSourceFeed(sourceId) }
    }

    private suspend fun loadSourceFeed(sourceId: String) {
        if (sourceId == "direct") {
            val cached = container.videoRepository.observeVideosForSource("direct").first()
            _feedStatus.value = if (cached.isNotEmpty()) FeedStatus.Ready(cached.size) else FeedStatus.Unsupported(
                sourceId = "direct",
                sourceName = "Direct HTTPS Videos",
                baseUrl = "",
                reason = "Paste any permitted direct HTTPS video URL (.mp4, .m3u8, .webm) to play natively in Media3 ExoPlayer.",
            )
            return
        }
        val cfg = container.sourceRepository.getById(sourceId)
            ?: container.sourceRepository.allStaticConfigs.firstOrNull { it.sourceId == sourceId }
            ?: return
        val adapter = SourceAdapterRegistry.getById(sourceId) ?: return
        _feedStatus.value = FeedStatus.Loading
        val customUrl = cfg.apiEndpointUrl?.takeIf { it.isNotBlank() }
        // Zero user API key needed: automatically checks your backend feed endpoint first when no custom URL is set.
        val resolvedFeedUrl = customUrl ?: ViewerBackendClient.autoFeedUrl(sourceId, page = 1)
        when (val result = adapter.fetchVideos(resolvedFeedUrl, page = 1)) {
            is SourceFetchResult.Success -> {
                container.videoRepository.replaceSourceVideos(sourceId, result.items)
                container.sourceRepository.recordVisit(sourceId, null)
                _feedStatus.value = FeedStatus.Ready(result.items.size)
            }
            is SourceFetchResult.Unsupported -> {
                val cached = container.videoRepository.observeVideosForSource(sourceId).first()
                container.sourceRepository.recordVisit(sourceId, null)
                _feedStatus.value = if (cached.isNotEmpty()) {
                    FeedStatus.Ready(cached.size)
                } else {
                    FeedStatus.Unsupported(result.sourceId, result.sourceName, cfg.baseUrl, result.reason)
                }
            }
            is SourceFetchResult.Error -> {
                val cached = container.videoRepository.observeVideosForSource(sourceId).first()
                if (customUrl == null) {
                    container.sourceRepository.recordVisit(sourceId, null)
                    _feedStatus.value = if (cached.isNotEmpty()) {
                        FeedStatus.Ready(cached.size)
                    } else {
                        FeedStatus.Unsupported(
                            sourceId = sourceId,
                            sourceName = cfg.name,
                            baseUrl = cfg.baseUrl,
                            reason = "No API key needed. Server feed for ${cfg.name} is offline or not deployed yet — paste a direct HTTPS video URL (.mp4 / .m3u8) to play natively.",
                        )
                    }
                } else {
                    container.sourceRepository.recordVisit(sourceId, result.message)
                    _feedStatus.value = FeedStatus.Error(result.sourceId, result.sourceName, result.message)
                }
            }
        }
    }

    fun configureSourceFeedEndpoint(sourceId: String, rawUrl: String?) {
        viewModelScope.launch {
            val ok = container.sourceRepository.setApiEndpoint(sourceId, rawUrl)
            if (!ok) {
                emitToast("Invalid URL — HTTPS feed endpoint required")
                return@launch
            }
            emitToast(if (rawUrl.isNullOrBlank()) "Feed URL cleared" else "Feed URL saved — refreshing")
            if (_activeSourceId.value == sourceId) {
                loadSourceFeed(sourceId)
            }
        }
    }

    /** Adds a user-provided direct HTTPS video URL into the native Media3 feed (no fake URLs). */
    fun addAndPlayDirectVideo(rawUrl: String, titleInput: String? = null) {
        val safeUrl = UrlValidator.normalizeHttpsUrl(rawUrl)
        if (safeUrl == null) {
            emitToast("Enter a valid HTTPS video URL")
            return
        }
        viewModelScope.launch {
            val host = UrlValidator.extractHost(safeUrl).ifBlank { "direct" }
            val matchedSrc = sources.value.firstOrNull { host == it.host || host.endsWith(".${it.host}") }
            val srcId = matchedSrc?.sourceId ?: "direct"
            val srcName = matchedSrc?.name ?: host.ifBlank { "Direct Stream" }
            val videoId = VideoIdGenerator.create(srcId, safeUrl)
            val entity = VideoMetadataEntity(
                videoId = videoId,
                sourceId = srcId,
                sourceName = srcName,
                originalUrl = safeUrl,
                mediaUrl = safeUrl,
                thumbnailUrl = null,
                title = titleInput?.trim()?.takeIf { it.isNotBlank() } ?: "$srcName Video",
                sortOrder = -1,
                fetchedAt = System.currentTimeMillis(),
            )
            container.videoRepository.addDirectVideo(entity)
            _activeSourceId.value = srcId
            _feedStatus.value = FeedStatus.Ready(1)
            bindFeedVideo(entity, nextVideo = null)
        }
    }

    fun bindFeedVideo(video: VideoMetadataEntity, nextVideo: VideoMetadataEntity?) {
        if (currentActiveMeta?.videoId != video.videoId) {
            saveCurrentPlaybackProgress()
        }
        currentActiveMeta = video
        currentActiveLiked = null
        viewModelScope.launch {
            val savedPos = container.playbackHistoryRepository.getSavedPosition(video.videoId)
            playerController.bindAndPlay(
                videoId = video.videoId,
                mediaUrl = video.mediaUrl,
                startPositionMs = savedPos,
                autoplay = settings.value.autoplay,
                defaultVolume = settings.value.defaultVolume,
            )
        }
        prefetchNext(nextVideo)
    }

    /** Exact-video loader for LikedPlayerScreen — NEVER reads Home feed index. */
    suspend fun loadLikedVideoById(videoId: String): LikedVideo? {
        val liked = container.likedRepository.getByVideoId(videoId) ?: return null
        saveCurrentPlaybackProgress()
        currentActiveMeta = null
        currentActiveLiked = liked
        val media = liked.mediaUrl
        if (!media.isNullOrBlank()) {
            val savedPos = container.playbackHistoryRepository.getSavedPosition(liked.videoId)
            playerController.bindAndPlay(
                videoId = liked.videoId,
                mediaUrl = media,
                startPositionMs = savedPos,
                autoplay = settings.value.autoplay,
                defaultVolume = settings.value.defaultVolume,
            )
        } else {
            playerController.stopAndUnbind()
        }
        return liked
    }

    fun stopActivePlayer() {
        saveCurrentPlaybackProgress()
        playerController.stopAndUnbind()
    }

    fun pauseActivePlayer() {
        saveCurrentPlaybackProgress()
        playerController.pause()
    }

    fun resumeActivePlayer() {
        playerController.resumeIfBound(settings.value.autoplay)
    }

    fun saveCurrentPlaybackProgress() {
        val st = playerController.state.value
        val vid = st.boundVideoId ?: return
        val meta = currentActiveMeta?.takeIf { it.videoId == vid }
        val liked = currentActiveLiked?.takeIf { it.videoId == vid }
        val sourceId = meta?.sourceId ?: liked?.sourceId ?: return
        val originalUrl = meta?.originalUrl ?: liked?.originalUrl ?: return
        val mediaUrl = meta?.mediaUrl ?: liked?.mediaUrl
        val thumb = meta?.thumbnailUrl ?: liked?.thumbnailUrl
        val title = meta?.title ?: liked?.title
        val (pos, dur) = playerController.pollPosition()
        viewModelScope.launch {
            container.playbackHistoryRepository.saveProgress(
                videoId = vid,
                sourceId = sourceId,
                originalUrl = originalUrl,
                mediaUrl = mediaUrl,
                thumbnailUrl = thumb,
                title = title,
                positionMs = pos,
                durationMs = dur,
            )
        }
    }

    private fun prefetchNext(next: VideoMetadataEntity?) {
        prefetchJob?.cancel()
        if (next == null) return
        prefetchJob = viewModelScope.launch {
            next.thumbnailUrl?.let { thumb ->
                runCatching {
                    app.imageLoader.enqueue(
                        ImageRequest.Builder(app).data(thumb).build(),
                    )
                }
            }
            MediaCacheProvider.prefetchNextHead(app, next.mediaUrl)
        }
    }

    fun toggleLike(video: VideoMetadataEntity) {
        viewModelScope.launch {
            val saved = container.likedRepository.toggleLike(
                videoId = video.videoId,
                sourceId = video.sourceId,
                originalUrl = video.originalUrl,
                mediaUrl = video.mediaUrl,
                thumbnailUrl = video.thumbnailUrl,
                title = video.title,
            )
            emitToast(if (saved) "Saved to Liked" else "Removed from Liked")
        }
    }

    fun toggleLike(liked: LikedVideo) {
        viewModelScope.launch {
            val saved = container.likedRepository.toggleLike(
                videoId = liked.videoId,
                sourceId = liked.sourceId,
                originalUrl = liked.originalUrl,
                mediaUrl = liked.mediaUrl,
                thumbnailUrl = liked.thumbnailUrl,
                title = liked.title,
            )
            emitToast(if (saved) "Saved to Liked" else "Removed from Liked")
        }
    }

    fun toggleLikeWebPage(sourceId: String, originalUrl: String, title: String?) {
        val safeUrl = UrlValidator.normalizeHttpsUrl(originalUrl)
        if (safeUrl == null) {
            emitToast("Invalid URL")
            return
        }
        viewModelScope.launch {
            val id = VideoIdGenerator.create(sourceId, safeUrl)
            val saved = container.likedRepository.toggleLike(
                videoId = id,
                sourceId = sourceId,
                originalUrl = safeUrl,
                mediaUrl = null,
                thumbnailUrl = null,
                title = title?.trim()?.takeIf { it.isNotBlank() } ?: SourceRepository.nameFor(sourceId),
            )
            emitToast(if (saved) "Saved to Liked" else "Removed from Liked")
        }
    }

    fun removeLikedById(videoId: String) {
        viewModelScope.launch {
            container.likedRepository.unlike(videoId)
            emitToast("Removed from Liked")
        }
    }

    fun enqueueDownload(rawUrl: String, sourceName: String = "Media") {
        viewModelScope.launch {
            val result = container.downloadRepository.enqueueDownload(
                url = rawUrl,
                contentDisposition = null,
                mimeType = "video/mp4",
                sourceName = sourceName,
            )
            result.onSuccess {
                emitToast("Download started: ${it.fileName}")
                startDownloadPolling()
            }.onFailure {
                emitToast(it.message ?: "Download failed")
            }
        }
    }

    fun openDownload(item: DownloadEntity) {
        container.downloadRepository.openDownload(item).onFailure {
            emitToast(it.message ?: "No app available to open file")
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

    fun setSourceQuery(q: String) { _sourceQuery.value = q }
    fun confirmAge() = viewModelScope.launch { container.settingsRepository.setAgeConfirmed(true) }
    fun resetAgeGate() = viewModelScope.launch { container.settingsRepository.setAgeConfirmed(false); emitToast("18+ confirmation reset") }

    fun setDefaultSource(sourceId: String) = viewModelScope.launch {
        container.settingsRepository.setDefaultSource(sourceId)
        container.sourceRepository.setDefaultSource(sourceId)
        emitToast("Default source: ${SourceRepository.nameFor(sourceId)}")
    }

    fun setAmoledTheme(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setAmoledTheme(enabled) }
    fun setPinkAccent(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setPinkAccent(enabled) }
    fun setPaletteId(id: String) = viewModelScope.launch { container.settingsRepository.setPaletteId(id) }
    fun setLoadingShapesOn(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setLoadingShapesOn(enabled) }
    fun setLoadingShapeSet(idx: Int) = viewModelScope.launch { container.settingsRepository.setLoadingShapeSet(idx) }
    fun setDynamicControls(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setDynamicControls(enabled) }
    fun setFullscreenMode(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setFullscreenMode(enabled)
        playerController.setFullscreen(enabled)
    }
    fun setAutoplay(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setAutoplay(enabled) }
    fun setDefaultVolume(vol: Float) = viewModelScope.launch {
        container.settingsRepository.setDefaultVolume(vol)
        playerController.setVolume(vol)
    }
    fun setPreferredQuality(q: String) = viewModelScope.launch { container.settingsRepository.setPreferredQuality(q) }
    fun setAllowLandscape(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setAllowLandscape(enabled) }

    fun clearHistory() = viewModelScope.launch {
        container.playbackHistoryRepository.clearAll()
        container.sourceRepository.clearHistoryMeta()
        emitToast("Playback history cleared")
    }

    fun clearCache() = viewModelScope.launch {
        MediaCacheProvider.clearDiskCache(app)
        app.imageLoader.diskCache?.clear()
        emitToast("Media cache cleared")
    }

    fun clearThumbnails() = viewModelScope.launch {
        app.imageLoader.memoryCache?.clear()
        emitToast("Thumbnail cache cleared")
    }

    fun clearLikedHistory() = viewModelScope.launch {
        container.likedRepository.clearAll()
        emitToast("Liked history cleared")
    }

    // Real-time ad unlock backend sync
    suspend fun startAdUnlock(): ViewerUnlockStart =
        ViewerBackendClient.startUnlockSession(app, container.settingsRepository, settings.value)

    suspend fun verifyAdUnlock(sessionId: String, code: String = ""): ViewerUnlockVerify {
        val res = ViewerBackendClient.verifyUnlockSession(app, container.settingsRepository, settings.value, sessionId, code)
        if (res.verified) emitToast(res.message)
        return res
    }

    fun syncBackendNow() = viewModelScope.launch {
        lastResumeSyncMs = System.currentTimeMillis()
        val ok = ViewerBackendClient.syncConfigAndDevice(app, container.settingsRepository)
        emitToast(if (ok) "Synced with server" else "Server unreachable")
    }

    fun syncBackendOnResume() {
        val now = System.currentTimeMillis()
        if (now - lastResumeSyncMs < 15_000L) return
        lastResumeSyncMs = now
        viewModelScope.launch {
            ViewerBackendClient.syncConfigAndDevice(app, container.settingsRepository)
        }
    }

    fun clearPendingAdSession() = viewModelScope.launch {
        container.settingsRepository.setPendingSession("")
    }

    fun emitToast(message: String) {
        _toastMessage.tryEmit(message)
    }

    override fun onCleared() {
        posPollJob?.cancel()
        prefetchJob?.cancel()
        downloadPollJob?.cancel()
        playerController.release()
        super.onCleared()
    }
}
