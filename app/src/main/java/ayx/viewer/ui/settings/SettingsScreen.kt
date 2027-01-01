package ayx.viewer.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ayx.viewer.BuildConfig
import ayx.viewer.data.models.ViewerSettings
import ayx.viewer.data.repository.SourceRepository
import ayx.viewer.theme.AYX_VIEWER_PALETTES
import ayx.viewer.theme.AyXColors
import ayx.viewer.ui.components.ViewerHeroMorphEmblem
import ayx.viewer.ui.components.ViewerLoadingShapes
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(
    settings: ViewerSettings,
    onOpenAdUnlock: () -> Unit,
    onSyncBackend: () -> Unit,
    onSetDefaultSource: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearCache: () -> Unit,
    onClearThumbnails: () -> Unit,
    onSetAmoledTheme: (Boolean) -> Unit,
    onSetPinkAccent: (Boolean) -> Unit,
    onSetPaletteId: (String) -> Unit,
    onSetLoadingShapesOn: (Boolean) -> Unit,
    onSetLoadingShapeSet: (Int) -> Unit,
    onSetDynamicControls: (Boolean) -> Unit,
    onSetFullscreenMode: (Boolean) -> Unit,
    onSetAutoplay: (Boolean) -> Unit,
    onSetDefaultVolume: (Float) -> Unit,
    onSetPreferredQuality: (String) -> Unit,
    onSetAllowLandscape: (Boolean) -> Unit,
    onClearBrowsingData: () -> Unit,
    onClearLikedHistory: () -> Unit,
    onSetSafeBrowsing: (Boolean) -> Unit,
    onSetThirdPartyCookies: (Boolean) -> Unit,
    onResetAgeGate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeDialog by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val defaultSourceName = remember(settings.defaultSourceId) {
        SourceRepository.getById(settings.defaultSourceId).name
    }
    val unlocked = settings.isUnlocked(nowMs)
    val liveClock = settings.formatLiveCountdown(nowMs)
    val accent = MaterialTheme.colorScheme.primary

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // AyXlate-style Live Ad Timer Hero Card
        item(key = "ad_timer_card") {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ViewerHeroMorphEmblem(
                            badgeSizeDp = 52,
                            color = accent.copy(alpha = 0.22f),
                            enabled = settings.loadingShapesOn,
                            shapeSet = settings.loadingShapeSet,
                        ) {
                            Icon(Icons.Filled.LockOpen, null, tint = accent, modifier = Modifier.size(22.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (!settings.adEnabled) "Unlocked (No Ads)" else if (unlocked) "Active · $liveClock left" else "Ad Timer Locked",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${settings.stepDurations.size}-step browser check · +${ViewerSettings.formatMinutes(settings.unlockMinutes)} reward",
                                style = MaterialTheme.typography.bodyMedium,
                                fontSize = 12.sp,
                            )
                        }
                        IconButton(onClick = onSyncBackend) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Sync server", tint = Color.White)
                        }
                    }
                    Button(
                        onClick = onOpenAdUnlock,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = if (accent == Color.White) Color(0xFF0A0D10) else Color.White,
                        ),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) {
                        Text(if (unlocked) "Extend Watch Time" else "Watch Ads to Unlock", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item(key = "sec_general") {
            SettingsSection("General") {
                ActionRow("Default source", defaultSourceName) { activeDialog = "default_source" }
                RowDivider()
                ActionRow("Clear browsing history", "Remove last visited records") { onClearHistory() }
                RowDivider()
                ActionRow("Clear cache", "Purge WebView and disk image cache") { onClearCache() }
                RowDivider()
                ActionRow("Clear thumbnails", "Delete cached liked thumbnails") { onClearThumbnails() }
            }
        }

        item(key = "sec_appearance") {
            SettingsSection("Appearance") {
                ToggleRow("AMOLED Dark Theme", "Pure black #000000 background", settings.amoledTheme, onSetAmoledTheme)
                RowDivider()
                ToggleRow("Pink accent colour", "Use #FF315B highlight accent on Mono OLED", settings.pinkAccent, onSetPinkAccent)
                RowDivider()
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Colour Palette", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AYX_VIEWER_PALETTES.forEach { p ->
                            val sel = p.id == settings.paletteId
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { onSetPaletteId(p.id) },
                            ) {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(p.primary)
                                        .border(if (sel) 2.5.dp else 1.dp, if (sel) Color.White else Color.White.copy(alpha = 0.16f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (sel) {
                                        Icon(
                                            Icons.Outlined.Check,
                                            null,
                                            tint = if (p.primary == Color.White) Color.Black else Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(p.name.substringBefore(" "), fontSize = 10.sp, color = AyXColors.TextSecondary)
                            }
                        }
                    }
                }
                RowDivider()
                ToggleRow("Loading shapes (M3 Morph)", "Animated badge morphing behind icons", settings.loadingShapesOn, onSetLoadingShapesOn)
                if (settings.loadingShapesOn) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ViewerLoadingShapes.names.forEachIndexed { idx, name ->
                            FilterChip(
                                selected = settings.loadingShapeSet == idx,
                                onClick = { onSetLoadingShapeSet(idx) },
                                label = { Text(name, fontSize = 12.sp) },
                            )
                        }
                    }
                }
                RowDivider()
                ToggleRow("Dynamic control visibility", "Auto-fade player controls when idle", settings.dynamicControls, onSetDynamicControls)
                RowDivider()
                ToggleRow("Fullscreen mode", "Hide bottom capsule on Home", settings.fullscreenMode, onSetFullscreenMode)
            }
        }

        item(key = "sec_playback") {
            SettingsSection("Playback") {
                ToggleRow("Autoplay", "Start direct video streams automatically", settings.autoplay, onSetAutoplay)
                RowDivider()
                ActionRow("Default volume", "${(settings.defaultVolume * 100).toInt()}%") { activeDialog = "volume" }
                RowDivider()
                ActionRow("Playback quality", settings.preferredQuality) { activeDialog = "quality" }
                RowDivider()
                ToggleRow("Landscape playback", "Allow rotation during playback", settings.allowLandscape, onSetAllowLandscape)
            }
        }

        item(key = "sec_privacy") {
            SettingsSection("Privacy") {
                ActionRow("Clear browsing data", "Wipe cookies, history, and WebView cache") { activeDialog = "confirm_clear_data" }
                RowDivider()
                ActionRow("Clear liked history", "Remove all saved Liked videos") { activeDialog = "confirm_clear_liked" }
                RowDivider()
                ToggleRow("Safe Browsing", "Warn about unsafe or deceptive sites", settings.safeBrowsingEnabled, onSetSafeBrowsing)
                RowDivider()
                ToggleRow("Third-party cookies", "Disabled by default for stronger privacy", settings.allowThirdPartyCookies, onSetThirdPartyCookies)
                RowDivider()
                ActionRow("18+ confirmation", if (settings.ageConfirmed) "Confirmed (tap to reset)" else "Required") { onResetAgeGate() }
            }
        }

        item(key = "sec_about") {
            SettingsSection("About") {
                InfoRow("Application", "AyX Viewer")
                RowDivider()
                InfoRow("Version", BuildConfig.VERSION_NAME)
                RowDivider()
                ActionRow("Developer information", "Kotlin · Compose · Room · Media3 · AyXlate UI") { activeDialog = "developer" }
                RowDivider()
                ActionRow("Privacy Policy", "On-device storage, zero tracking") { activeDialog = "privacy_policy" }
                RowDivider()
                ActionRow("Open Source Licences", "AndroidX, Media3, Coil, Room, DataStore") { activeDialog = "licences" }
            }
        }
    }

    when (activeDialog) {
        "default_source" -> {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                title = { Text("Default Source", color = Color.White) },
                text = {
                    LazyColumn(modifier = Modifier.height(340.dp)) {
                        items(SourceRepository.sources, key = { it.id }) { src ->
                            val selected = src.id == settings.defaultSourceId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSetDefaultSource(src.id)
                                        activeDialog = null
                                    }
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(src.name, color = Color.White, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                                    Text(src.host, style = MaterialTheme.typography.bodyMedium, fontSize = 11.sp)
                                }
                                if (selected) Icon(Icons.Outlined.Check, null, tint = accent)
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = AyXColors.Hairline)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Close", color = accent) }
                },
            )
        }
        "volume" -> {
            var tempVol by remember(settings.defaultVolume) { mutableFloatStateOf(settings.defaultVolume) }
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                title = { Text("Default Volume", color = Color.White) },
                text = {
                    Column {
                        Text("${(tempVol * 100).toInt()}%", color = accent, fontWeight = FontWeight.SemiBold)
                        Slider(
                            value = tempVol,
                            onValueChange = { tempVol = it },
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = AyXColors.CardElevated,
                            ),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onSetDefaultVolume(tempVol); activeDialog = null }) {
                        Text("Save", color = accent)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Cancel", color = AyXColors.TextSecondary) }
                },
            )
        }
        "quality" -> {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                title = { Text("Playback Quality", color = Color.White) },
                text = {
                    Column {
                        ViewerSettings.QUALITY_OPTIONS.forEach { option ->
                            val selected = option == settings.preferredQuality
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSetPreferredQuality(option); activeDialog = null }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(option, color = Color.White, modifier = Modifier.weight(1f))
                                if (selected) Icon(Icons.Outlined.Check, null, tint = accent)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Close", color = accent) }
                },
            )
        }
        "confirm_clear_data" -> {
            ConfirmClearDialog(
                title = "Clear browsing data?",
                body = "This removes cookies, browsing history, and cached WebView files.",
                onConfirm = { onClearBrowsingData(); activeDialog = null },
                onDismiss = { activeDialog = null },
            )
        }
        "confirm_clear_liked" -> {
            ConfirmClearDialog(
                title = "Clear liked history?",
                body = "All saved video links and cached thumbnails will be removed.",
                onConfirm = { onClearLikedHistory(); activeDialog = null },
                onDismiss = { activeDialog = null },
            )
        }
        "developer" -> {
            SimpleInfoDialog(
                title = "AyX Viewer",
                body = "Version ${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})\n\nNative Android multi-source viewer styled with AyXlate's Round-40 header, monochrome tonal cards, M3 morphing shapes, and real-time 3-step ad timer unlock.",
                onDismiss = { activeDialog = null },
            )
        }
        "privacy_policy" -> {
            SimpleInfoDialog(
                title = "Privacy Policy",
                body = "All Liked URLs, browsing history, downloads metadata, and preferences stay local on your device. Only a salted device hash is sent to imayx.in when checking your ad-unlock timer. Third-party sites follow their own privacy policies.",
                onDismiss = { activeDialog = null },
            )
        }
        "licences" -> {
            SimpleInfoDialog(
                title = "Open Source Licences",
                body = "• AndroidX Core, Activity, Lifecycle, Navigation, WebKit (Apache 2.0)\n• Jetpack Compose & Material 3 (Apache 2.0)\n• Room & DataStore (Apache 2.0)\n• AndroidX Media3 ExoPlayer (Apache 2.0)\n• Coil Image Loader (Apache 2.0)\n• Kotlin Coroutines (Apache 2.0)",
                onDismiss = { activeDialog = null },
            )
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            text = title.uppercase(),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) { content() }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = AyXColors.TextSecondary,
                uncheckedTrackColor = AyXColors.CardElevated,
                uncheckedBorderColor = AyXColors.Hairline,
            ),
        )
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, fontSize = 12.sp)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = AyXColors.TextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(thickness = 0.5.dp, color = AyXColors.Hairline, modifier = Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun ConfirmClearDialog(title: String, body: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(title, color = Color.White) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Clear", color = AyXColors.Error, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = AyXColors.TextSecondary) }
        },
    )
}

@Composable
private fun SimpleInfoDialog(title: String, body: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(title, color = Color.White) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK", color = MaterialTheme.colorScheme.primary) }
        },
    )
}
