package ayx.viewer.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "source_configs")
data class SourceConfigEntity(
    @PrimaryKey val sourceId: String,
    val name: String,
    val baseUrl: String,
    val host: String,
    val faviconUrl: String,
    val apiEndpointUrl: String? = null,
    val isEnabled: Boolean = true,
    val isDefault: Boolean = false,
    val supportsOfficialFeed: Boolean = false,
    val lastVisitedAt: Long = 0L,
    val lastError: String? = null,
)
