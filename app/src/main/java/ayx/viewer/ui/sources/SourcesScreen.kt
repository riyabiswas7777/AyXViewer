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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ayx.viewer.data.models.BrowsingHistoryEntity
import ayx.viewer.data.models.VideoSource
import ayx.viewer.data.repository.SourceRepository
import ayx.viewer.theme.AyXColors
import ayx.viewer.ui.components.SourceFavicon
import ayx.viewer.ui.components.formatVisitedTime

@Composable
fun SourcesScreen(
    query: String,
    activeSourceId: String,
    defaultSourceId: String,
    history: List<BrowsingHistoryEntity>,
    onQueryChange: (String) -> Unit,
    onOpenSource: (VideoSource) -> Unit,
    onRefreshCurrent: () -> Unit,
    onSetDefault: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sources = remember(query) { SourceRepository.filter(query) }
    val historyById = remember(history) { history.associateBy { it.sourceId } }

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
            Column(modifier = Modifier.weight(1f)) {
                Text("Sources", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "${SourceRepository.sources.size} supported sources",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            IconButton(onClick = onRefreshCurrent) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh active source", tint = Color.White)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search sources", color = AyXColors.TextSecondary) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = AyXColors.TextSecondary) },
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 104.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(sources, key = { it.id }) { src ->
                val visit = historyById[src.id]
                val isCurrent = src.id == activeSourceId
                val isDefault = src.id == defaultSourceId
                SourceCard(
                    source = src,
                    isCurrent = isCurrent,
                    isDefault = isDefault,
                    lastVisited = visit?.visitedAt ?: 0L,
                    lastError = visit?.lastError,
                    onOpen = { onOpenSource(src) },
                    onSetDefault = { onSetDefault(src.id) },
                )
            }
        }
    }
}

@Composable
private fun SourceCard(
    source: VideoSource,
    isCurrent: Boolean,
    isDefault: Boolean,
    lastVisited: Long,
    lastError: String?,
    onOpen: () -> Unit,
    onSetDefault: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AyXColors.Card,
        border = BorderStroke(
            width = if (isCurrent) 1.dp else 0.5.dp,
            color = if (isCurrent) MaterialTheme.colorScheme.primary else AyXColors.Hairline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SourceFavicon(source.faviconUrl, source.name, size = 38.dp)
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onSetDefault,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = if (isDefault) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Set default source",
                        tint = if (isDefault) MaterialTheme.colorScheme.primary else AyXColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(
                            color = when {
                                !lastError.isNullOrBlank() -> AyXColors.Error
                                source.isActive -> AyXColors.Success
                                else -> AyXColors.TextMuted
                            },
                            shape = CircleShape,
                        ),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = source.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = source.host,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (!lastError.isNullOrBlank()) "Error: $lastError" else formatVisitedTime(lastVisited),
                color = if (!lastError.isNullOrBlank()) AyXColors.Error else AyXColors.TextMuted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
