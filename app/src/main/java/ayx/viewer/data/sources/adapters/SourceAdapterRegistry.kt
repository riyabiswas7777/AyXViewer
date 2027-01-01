package ayx.viewer.data.sources.adapters

import ayx.viewer.data.sources.SourceAdapter

object SourceAdapterRegistry {

    val adapters: List<SourceAdapter> = listOf(
        PinPornAdapter(),
        ReelsMunkeyAdapter(),
        XxxFollowAdapter(),
        XxTokAdapter(),
        ShortsXxxAdapter(),
        SwagLiveAdapter(),
        ViralXxxPornAdapter(),
    )

    private val byId: Map<String, SourceAdapter> = adapters.associateBy { it.sourceId }

    fun getById(sourceId: String): SourceAdapter? = byId[sourceId]
}
