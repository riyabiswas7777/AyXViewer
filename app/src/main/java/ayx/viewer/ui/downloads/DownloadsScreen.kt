package ayx.viewer.ui.downloads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import ayx.viewer.data.models.DownloadEntity
import ayx.viewer.data.models.DownloadStatus
import ayx.viewer.security.UrlValidator
import ayx.viewer.theme.AyXColors
import ayx.viewer.ui.components.AmoledEmptyState
import ayx.viewer.ui.components.formatBytes

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    onAddUrlDownload: (String) -> Unit,
    onOpen: (DownloadEntity) -> Unit,
    onDelete: (DownloadEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddDialog by remember { mutableStateOf(false) }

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
            Column(modifier = Modifier.weight(1f)) {
                Text("Downloads", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "${downloads.size} item${if (downloads.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            IconButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "Add permitted download URL", tint = Color.White)
            }
        }

        if (downloads.isEmpty()) {
            AmoledEmptyState(
                icon = Icons.Outlined.Download,
                title = "No downloads yet",
                subtitle = "Downloads appear here when a website provides a permitted download link, or when you add a direct HTTPS media URL.",
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(downloads, key = { it.downloadId }) { item ->
                    DownloadCard(
                        item = item,
                        onOpen = { onOpen(item) },
                        onDelete = { onDelete(item) },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        var urlInput by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = AyXColors.Card,
            title = { Text("Download HTTPS media", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Only add links where downloading is permitted by the website.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = {
                            urlInput = it
                            error = null
                        },
                        placeholder = { Text("https://example.com/video.mp4", color = AyXColors.TextSecondary) },
                        singleLine = true,
                        isError = error != null,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = AyXColors.Hairline,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    error?.let {
                        Text(it, color = AyXColors.Error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val safe = UrlValidator.normalizeHttpsUrl(urlInput)
                        if (safe == null) {
                            error = "Enter a valid HTTPS URL."
                        } else {
                            showAddDialog = false
                            onAddUrlDownload(safe)
                        }
                    },
                ) {
                    Text("Download", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", color = AyXColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun DownloadCard(
    item: DownloadEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val badgeColor = when (item.status) {
        DownloadStatus.COMPLETED -> AyXColors.Success
        DownloadStatus.FAILED -> AyXColors.Error
        DownloadStatus.PAUSED -> AyXColors.Warning
        else -> MaterialTheme.colorScheme.primary
    }
    val sizeText = when {
        item.totalBytes > 0L && item.status == DownloadStatus.COMPLETED -> formatBytes(item.totalBytes)
        item.totalBytes > 0L -> "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
        item.downloadedBytes > 0L -> formatBytes(item.downloadedBytes)
        else -> "Waiting..."
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AyXColors.Card,
        border = BorderStroke(0.5.dp, AyXColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.status,
                            color = badgeColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "$sizeText · ${item.sourceName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (item.status == DownloadStatus.COMPLETED) {
                    IconButton(onClick = onOpen, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = "Open file",
                            tint = Color.White,
                        )
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete download",
                        tint = AyXColors.Error,
                    )
                }
            }
            if (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.PENDING || item.status == DownloadStatus.PAUSED) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (item.progress / 100f).coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = AyXColors.CardElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                )
            }
        }
    }
}
