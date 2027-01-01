package ayx.viewer.ui.liked

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ayx.viewer.data.models.LikedVideo
import ayx.viewer.data.repository.SourceRepository
import ayx.viewer.security.UrlValidator
import ayx.viewer.theme.AyXColors
import ayx.viewer.ui.components.AmoledEmptyState
import ayx.viewer.ui.components.SourceFavicon
import coil.compose.SubcomposeAsyncImage

@Composable
fun LikedScreen(
    items: List<LikedVideo>,
    onOpenVideo: (LikedVideo) -> Unit,
    onCopyUrl: (String) -> Unit,
    onUnlike: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var gridMode by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Liked", style = MaterialTheme.typography.headlineSmall)
                Text("${items.size} saved", style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = { gridMode = !gridMode }) {
                Icon(
                    imageVector = if (gridMode) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                    contentDescription = "Toggle layout",
                    tint = Color.White,
                )
            }
        }

        if (items.isEmpty()) {
            AmoledEmptyState(
                icon = Icons.Outlined.FavoriteBorder,
                title = "No liked videos yet",
                subtitle = "Tap the heart button on any video to save its permanent ID, media link, and playback position here.",
                modifier = Modifier.weight(1f),
            )
        } else if (gridMode) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 104.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(items, key = { it.videoId }) { item ->
                    LikedGridCard(
                        item = item,
                        onOpen = { onOpenVideo(item) },
                        onCopy = { onCopyUrl(item.originalUrl) },
                        onUnlike = { onUnlike(item.videoId) },
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(items, key = { it.videoId }) { item ->
                    LikedListRow(
                        item = item,
                        onOpen = { onOpenVideo(item) },
                        onCopy = { onCopyUrl(item.originalUrl) },
                        onUnlike = { onUnlike(item.videoId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LikedListRow(
    item: LikedVideo,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onUnlike: () -> Unit,
) {
    val srcName = remember(item.sourceId) { SourceRepository.nameFor(item.sourceId) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AyXColors.Card,
        border = BorderStroke(0.5.dp, AyXColors.Hairline),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LikedThumbnail(item.thumbnailUrl, item.originalUrl, srcName, Modifier.size(64.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(srcName, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                Text(item.title?.takeIf { it.isNotBlank() } ?: srcName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(item.originalUrl, style = MaterialTheme.typography.bodyMedium, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.ContentCopy, "Copy URL", tint = AyXColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onUnlike, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Favorite, "Unlike", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun LikedGridCard(
    item: LikedVideo,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onUnlike: () -> Unit,
) {
    val srcName = remember(item.sourceId) { SourceRepository.nameFor(item.sourceId) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AyXColors.Card,
        border = BorderStroke(0.5.dp, AyXColors.Hairline),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
    ) {
        Column(Modifier.padding(10.dp)) {
            Box {
                LikedThumbnail(item.thumbnailUrl, item.originalUrl, srcName, Modifier.fillMaxWidth().aspectRatio(1.25f))
                if (!item.mediaUrl.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.Center).size(32.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(srcName, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(item.title?.takeIf { it.isNotBlank() } ?: srcName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.originalUrl, style = MaterialTheme.typography.bodyMedium, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.ContentCopy, "Copy URL", tint = AyXColors.TextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onUnlike, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Favorite, "Unlike", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun LikedThumbnail(
    thumbnailUrl: String?,
    originalUrl: String,
    sourceName: String,
    modifier: Modifier = Modifier,
) {
    val safeThumb = thumbnailUrl?.takeIf { it.isNotBlank() }
    if (safeThumb != null) {
        SubcomposeAsyncImage(
            model = safeThumb,
            contentDescription = sourceName,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(RoundedCornerShape(12.dp)).background(AyXColors.CardElevated),
            error = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SourceFavicon(UrlValidator.faviconUrlFor(originalUrl), sourceName, size = 34.dp)
                }
            },
        )
    } else {
        Box(
            modifier = modifier.clip(RoundedCornerShape(12.dp)).background(AyXColors.CardElevated),
            contentAlignment = Alignment.Center,
        ) {
            SourceFavicon(UrlValidator.faviconUrlFor(originalUrl), sourceName, size = 34.dp)
        }
    }
}
