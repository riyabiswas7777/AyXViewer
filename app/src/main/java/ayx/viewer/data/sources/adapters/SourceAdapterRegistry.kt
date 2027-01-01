package ayx.viewer.data.sources.adapters

import ayx.viewer.data.sources.SourceAdapter

object SourceAdapterRegistry {

    val adapters: List<SourceAdapter> = listOf(
        TikPornAdapter(),
        XxxFollowAdapter(),
        NudiTokAdapter(),
        XFreeAdapter(),
        PornTokAdapter(),
        XxxTikAdapter(),
        FikFapAdapter(),
        FypttAdapter(),
        OgFapAdapter(),
        PinPornAdapter(),
        ShortsXxxAdapter(),
        ReddXxxAdapter(),
        OnlyScrollAdapter(),
        ReelsMunkeyAdapter(),
    )

    private val byId: Map<String, SourceAdapter> = adapters.associateBy { it.sourceId }

    fun getById(sourceId: String): SourceAdapter? = byId[sourceId]
}
