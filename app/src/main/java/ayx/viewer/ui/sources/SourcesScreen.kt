package ayx.viewer.ui.sources

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ayx.viewer.data.models.SourceConfigEntity
import ayx.viewer.theme.AyXColors
import ayx.viewer.ui.components.SourceFavicon
import ayx.viewer.ui.components.formatVisitedTime

@Composable
fun SourcesScreen(
    sources: List<SourceConfigEntity>,
    query: String,
    activeSourceId: String,
    defaultSourceId: String,
    onQueryChange: (String) -> Unit,
    onOpenSource: (String) -> Unit,
    onRefreshCurrent: () -> Unit,
    onSetDefault: (String) -> Unit,
    onSaveEndpoint: (sourceId: String, url: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filtered = remember(query, sources) {
        val q = query.trim()
        if (q.isEmpty()) sources else sources.filter {
            it.name.contains(q, ignoreCase = true) || it.host.contains(q, ignoreCase = true)
        }
    }
    var editingSource by remember { mutableStateOf<SourceConfigEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Sources", style = MaterialTheme.typography.headlineSmall)
                Text("${sources.size} adapters · Tap link icon to set HTTPS feed API", style = MaterialTheme.typography.bodyMedium, fontSize = 12.sp)
            }
            IconButton(onClick = onRefreshCurrent) {
                Icon(Icons.Outlined.Refresh, "Refresh active source", tint = Color.White)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search sources", color = AyXColors.TextSecondary) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = AyXColors.TextSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = AyXColors.Card,
                unfocusedContainerColor = AyXColors.Card,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = AyXColors.Hairline,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 104.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(filtered, key = { it.sourceId }) { src ->
                SourceCard(
                    source = src,
                    isCurrent = src.sourceId == activeSourceId,
                    isDefault = src.sourceId == defaultSourceId || src.isDefault,
                    onOpen = { onOpenSource(src.sourceId) },
                    onSetDefault = { onSetDefault(src.sourceId) },
                    onEditEndpoint = { editingSource = src },
                )
            }
        }
    }

    editingSource?.let { src ->
        var endpoint by remember(src.sourceId) { mutableStateOf(src.apiEndpointUrl.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editingSource = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("${src.name} Feed URL", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter an officially accessible HTTPS JSON feed returning { \"items\": [{ \"originalUrl\", \"mediaUrl\", \"thumbnailUrl\", \"title\" }] }.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 12.sp,
                    )
                    OutlinedTextField(
                        value = endpoint,
                        onValueChange = { endpoint = it },
                        placeholder = { Text("https://.../feed.json", color = AyXColors.TextSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = AyXColors.Hairline,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSaveEndpoint(src.sourceId, endpoint.trim().ifBlank { null })
                    editingSource = null
                }) {
                    Text("Save", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSource = null }) {
                    Text("Cancel", color = AyXColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun SourceCard(
    source: SourceConfigEntity,
    isCurrent: Boolean,
    isDefault: Boolean,
    onOpen: () -> Unit,
    onSetDefault: () -> Unit,
    onEditEndpoint: () -> Unit,
) {
    val hasFeed = !source.apiEndpointUrl.isNullOrBlank()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AyXColors.Card,
        border = BorderStroke(
            width = if (isCurrent) 1.dp else 0.5.dp,
            color = if (isCurrent) MaterialTheme.colorScheme.primary else AyXColors.Hairline,
        ),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SourceFavicon(source.faviconUrl, source.name, size = 36.dp)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onEditEndpoint, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Outlined.Link,
                        "Configure feed URL",
                        tint = if (hasFeed) AyXColors.Success else AyXColors.TextSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
                IconButton(onClick = onSetDefault, modifier = Modifier.size(30.dp)) {
                    Icon(
                        if (isDefault) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        "Set default",
                        tint = if (isDefault) MaterialTheme.colorScheme.primary else AyXColors.TextSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(7.dp)
                        .background(
                            color = when {
                                !source.lastError.isNullOrBlank() -> AyXColors.Error
                                hasFeed -> AyXColors.Success
                                else -> AyXColors.Warning
                            },
                            shape = CircleShape,
                        ),
                )
                Spacer(Modifier.width(6.dp))
                Text(source.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (hasFeed) "Feed configured" else "No public API",
                color = if (hasFeed) AyXColors.Success else AyXColors.TextSecondary,
                fontSize = 10.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (!source.lastError.isNullOrBlank()) "Error: ${source.lastError}" else formatVisitedTime(source.lastVisitedAt),
                color = if (!source.lastError.isNullOrBlank()) AyXColors.Error else AyXColors.TextMuted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
