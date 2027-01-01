package ayx.viewer

import ayx.viewer.data.models.LikedVideo
import ayx.viewer.data.models.VideoIdGenerator
import ayx.viewer.data.models.ViewerSettings
import ayx.viewer.data.repository.LikedRepository
import ayx.viewer.data.repository.LikedStore
import ayx.viewer.data.sources.FeedJsonParser
import ayx.viewer.data.sources.SourceFetchResult
import ayx.viewer.data.sources.adapters.SourceAdapterRegistry
import ayx.viewer.security.UrlValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.LinkedHashMap

/**
 * Persisted-map fake backing LikedStore so tests can simulate app restart
 * (destroying repository + creating a brand new instance over the same DB map).
 */
private class PersistedFakeLikedStore(
    private val backing: LinkedHashMap<String, LikedVideo>,
) : LikedStore {

    private val flow = MutableStateFlow(backing.values.sortedByDescending { it.likedAt })

    private fun emit() {
        flow.value = backing.values.sortedByDescending { it.likedAt }
    }

    override fun observeAll(): Flow<List<LikedVideo>> = flow

    override fun observeLikedIds(): Flow<Set<String>> = flow.map { list -> list.map { it.videoId }.toSet() }

    override suspend fun getByVideoId(videoId: String): LikedVideo? = backing[videoId]

    override suspend fun toggleLikeAtomic(video: LikedVideo): Boolean {
        return synchronized(backing) {
            if (backing.containsKey(video.videoId)) {
                backing.remove(video.videoId)
                emit()
                false
            } else {
                backing[video.videoId] = video
                emit()
                true
            }
        }
    }

    override suspend fun removeById(videoId: String) {
        synchronized(backing) {
            backing.remove(videoId)
            emit()
        }
    }

    override suspend fun clearAll() {
        synchronized(backing) {
            backing.clear()
            emit()
        }
    }
}

class LikeAndPlaybackTest {

    @Test
    fun mandatoryTenScenarioFlow_exactVideoIdentityAndRestartPersistence() = runTest {
        val dbBacking = LinkedHashMap<String, LikedVideo>()
        var repo = LikedRepository(PersistedFakeLikedStore(dbBacking))

        val idA = VideoIdGenerator.create("tik_porn", "https://tik.porn/video/alpha-101")
        val idB = VideoIdGenerator.create("xfree", "https://www.xfree.com/video/beta-202")
        assertNotEquals(idA, idB)

        // 1. Like Video A -> A becomes liked
        val likedA = repo.toggleLike(
            videoId = idA,
            sourceId = "tik_porn",
            originalUrl = "https://tik.porn/video/alpha-101",
            mediaUrl = "https://cdn.example.org/a.mp4",
            thumbnailUrl = "https://cdn.example.org/a.jpg",
            title = "Clip A",
        )
        assertTrue(likedA)
        assertTrue(repo.observeLikedIds().first().contains(idA))

        // 2. Scroll to Video B -> B remains unliked (no state leak!)
        assertFalse(repo.observeLikedIds().first().contains(idB))

        // 3. Like Video B -> both remain independently liked
        val likedB = repo.toggleLike(
            videoId = idB,
            sourceId = "xfree",
            originalUrl = "https://www.xfree.com/video/beta-202",
            mediaUrl = "https://cdn.example.org/b.mp4",
            thumbnailUrl = "https://cdn.example.org/b.jpg",
            title = "Clip B",
        )
        assertTrue(likedB)
        assertEquals(setOf(idA, idB), repo.observeLikedIds().first())

        // 4. Open Liked -> A and B appear (no duplicates!)
        val likedList = repo.observeAll().first()
        assertEquals(2, likedList.size)
        assertTrue(likedList.any { it.videoId == idA })
        assertTrue(likedList.any { it.videoId == idB })

        // 5. Tap Video A -> retrieves exact Video A (never feed index!)
        val resolvedA = repo.getByVideoId(idA)
        assertNotNull(resolvedA)
        assertEquals("https://cdn.example.org/a.mp4", resolvedA!!.mediaUrl)
        assertEquals("tik_porn", resolvedA.sourceId)

        // 6. Return and tap Video B -> retrieves exact Video B
        val resolvedB = repo.getByVideoId(idB)
        assertNotNull(resolvedB)
        assertEquals("https://cdn.example.org/b.mp4", resolvedB!!.mediaUrl)
        assertEquals("xfree", resolvedB.sourceId)

        // 7. Unlike A -> only A is removed, B stays liked
        repo.unlike(idA)
        assertEquals(setOf(idB), repo.observeLikedIds().first())
        assertNull(repo.getByVideoId(idA))
        assertNotNull(repo.getByVideoId(idB))

        // 8. Simulate app restart (new Repository instance over persisted DB map)
        repo = LikedRepository(PersistedFakeLikedStore(dbBacking))
        assertEquals(setOf(idB), repo.observeLikedIds().first())

        // 9. Open Liked again -> B still resolves exact saved URL and source
        val afterRestartB = repo.getByVideoId(idB)
        assertNotNull(afterRestartB)
        assertEquals("https://www.xfree.com/video/beta-202", afterRestartB!!.originalUrl)
        assertEquals("https://cdn.example.org/b.mp4", afterRestartB.mediaUrl)
        assertEquals("xfree", afterRestartB.sourceId)
    }

    @Test
    fun canonicalUrlAndVideoId_preventDuplicateEntries() = runTest {
        val backing = LinkedHashMap<String, LikedVideo>()
        val repo = LikedRepository(PersistedFakeLikedStore(backing))
        val id1 = VideoIdGenerator.create("tik_porn", "http://www.tik.porn/video/99/#section")
        val id2 = VideoIdGenerator.create("tik_porn", "https://tik.porn/video/99/")
        assertEquals(id1, id2)

        assertTrue(repo.toggleLike(null, "tik_porn", "http://www.tik.porn/video/99/#section", "https://cdn.example.org/99.mp4", null, "Title"))
        // Second toggle with normalized variant removes (unlikes) instead of duplicating!
        assertFalse(repo.toggleLike(null, "tik_porn", "https://tik.porn/video/99/", "https://cdn.example.org/99.mp4", null, "Title"))
        assertTrue(repo.observeAll().first().isEmpty())
    }

    @Test
    fun urlValidator_rejectsUnsafeSchemesAndUpgradesHttp() {
        assertEquals("https://example.org/v.mp4", UrlValidator.normalizeHttpsUrl("http://example.org/v.mp4"))
        assertNull(UrlValidator.normalizeHttpsUrl("javascript:alert(1)"))
        assertNull(UrlValidator.normalizeHttpsUrl("file:///etc/passwd"))
        assertNull(UrlValidator.normalizeHttpsUrl("content://media/external/video/1"))
        assertNull(UrlValidator.normalizeHttpsUrl("data:text/html,hello"))
        assertTrue(UrlValidator.isDirectVideoUrl("https://cdn.example.org/clip.mp4"))
        assertTrue(UrlValidator.isDirectVideoUrl("https://cdn.example.org/master.m3u8"))
        assertFalse(UrlValidator.isDirectVideoUrl("https://example.org/page"))
    }

    @Test
    fun sourceAdapters_all17RegisteredWithExactHardcodedUrls() = runTest {
        val expected = mapOf(
            "tik_porn" to "https://tik.porn/",
            "xxxfollow" to "https://www.xxxfollow.com/",
            "nuditok" to "https://nuditok.com/",
            "xfree" to "https://www.xfree.com/",
            "porntok" to "https://porntok.io/",
            "xxxtik" to "https://xxxtik.com/",
            "fikfap" to "https://fikfap.com/",
            "fyptt" to "https://fyptt.to/",
            "ogfap" to "https://ogfap.com/",
            "pin_porn" to "https://pin.porn/",
            "shorts_xxx" to "https://www.shorts.xxx/",
            "reddxxx" to "https://reddxxx.com/",
            "onlyscroll" to "https://onlyscroll.com/",
            "reelsmunkey" to "https://reelsmunkey.com/",
            "xxtok" to "https://xxtok.com/",
            "swag_live" to "https://swag.live/en",
            "viralxxxporn" to "https://viralxxxporn.com/",
        )
        assertEquals(17, SourceAdapterRegistry.adapters.size)
        val actual = SourceAdapterRegistry.adapters.associate { it.sourceId to it.baseUrl }
        assertEquals(expected, actual)
        for (adapter in SourceAdapterRegistry.adapters) {
            val res = adapter.fetchVideos(customFeedUrl = null, page = 1)
            assertTrue("Expected Unsupported for ${adapter.sourceId}", res is SourceFetchResult.Unsupported)
        }
    }

    @Test
    fun feedJsonParser_dropsUnsafeUrlsAndGeneratesStableIds() {
        val sample = """
            {
              "items": [
                {
                  "originalUrl": "https://tik.porn/video/abc",
                  "mediaUrl": "https://cdn.example.org/abc.mp4",
                  "thumbnailUrl": "https://cdn.example.org/abc.jpg",
                  "title": "Sample A",
                  "duration": 18
                },
                {
                  "originalUrl": "javascript:alert(1)",
                  "mediaUrl": "file:///sdcard/evil.mp4",
                  "title": "Blocked"
                }
              ]
            }
        """.trimIndent()
        val items = FeedJsonParser.parse(sample, "tik_porn", "Tik.Porn")
        assertEquals(1, items.size)
        assertEquals("Sample A", items[0].title)
        assertEquals(18_000L, items[0].durationMs)
        assertEquals(VideoIdGenerator.create("tik_porn", "https://tik.porn/video/abc"), items[0].videoId)
    }

    @Test
    fun viewerSettings_serverClockOffsetPreventsLocalClockTampering() {
        val localNow = 1_000_000L
        val serverNow = 5_000_000L
        val expiredOnServer = 4_900_000L
        val restored = ViewerSettings(
            adEnabled = true,
            unlockedUntilMs = expiredOnServer,
            serverTimeOffsetMs = serverNow - localNow,
            restoredFromPreviousInstall = true,
        )
        // Even though local phone clock was rolled back to 1_000_000 < 4_900_000, server time says expired!
        assertFalse(restored.isUnlocked(localNow))
        assertEquals("00:00:00", restored.formatLiveCountdown(localNow))

        val active = restored.copy(unlockedUntilMs = serverNow + 65_000L)
        assertTrue(active.isUnlocked(localNow))
        assertEquals("00:01:05", active.formatLiveCountdown(localNow))

        // Server ban MUST lock playback even when unlockedUntilMs is far in the future.
        val banned = active.copy(isBanned = true, adEnabled = false)
        assertFalse(banned.isUnlocked(localNow))
    }

    @Test
    fun viewerSettings_updateCheckDetectsNewerVersionCode() {
        val current = ViewerSettings(latestVersionCode = 1, latestVersionName = "1.0")
        assertFalse(current.hasUpdateAvailable(currentVersionCode = 1))

        val newer = ViewerSettings(
            latestVersionCode = 2,
            latestVersionName = "1.1",
            updateUrl = "https://imayx.in/update-reels",
            forceUpdate = true,
        )
        assertTrue(newer.hasUpdateAvailable(currentVersionCode = 1))
        assertFalse(newer.hasUpdateAvailable(currentVersionCode = 2))
    }

    @Test
    fun urlValidator_sameRootDomainBlocksOffSiteRedirects() {
        assertTrue(UrlValidator.isSameRootDomain("https://pin.porn/video/123", "pin.porn"))
        assertTrue(UrlValidator.isSameRootDomain("https://www.pin.porn/trending", "pin.porn"))
        assertTrue(UrlValidator.isSameRootDomain("https://m.pin.porn/watch", "pin.porn"))
        assertTrue(UrlValidator.isSameRootDomain("https://swag.live/en/reels", "swag.live"))
        assertFalse(UrlValidator.isSameRootDomain("https://fomo7.com/signup", "pin.porn"))
        assertFalse(UrlValidator.isSameRootDomain("https://evil-pin.porn.example/ad", "pin.porn"))
        assertFalse(UrlValidator.isSameRootDomain("javascript:alert(1)", "pin.porn"))
    }
}
