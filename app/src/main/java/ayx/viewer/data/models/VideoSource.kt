package ayx.viewer.data.models

data class VideoSource(
    val id: String,
    val name: String,
    val url: String,
    val host: String,
    val faviconUrl: String,
    val isActive: Boolean = true,
)

enum class SourceLoadState {
    IDLE,
    LOADING,
    READY,
    ERROR,
}
