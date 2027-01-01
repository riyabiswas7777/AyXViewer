package ayx.viewer.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ayx.viewer.BuildConfig
import ayx.viewer.ad.ViewerBackendClient
import ayx.viewer.data.models.ViewerSettings
import ayx.viewer.security.UrlValidator
import ayx.viewer.theme.AyXColors

@Composable
fun UpdateDialog(
    settings: ViewerSettings,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val mandatory = settings.forceUpdate
    val targetLabel = settings.latestVersionName.ifBlank { "Build ${settings.latestVersionCode}" }
    val rawUrl = settings.updateUrl.ifBlank { ViewerBackendClient.defaultUpdateWebUrl() }
    val sep = if (rawUrl.contains("?")) "&" else "?"
    val launchUrl = UrlValidator.normalizeHttpsUrl(
        "$rawUrl${sep}pkg=ayx.viewer&v=${BuildConfig.VERSION_CODE}",
    ) ?: ViewerBackendClient.defaultUpdateWebUrl()

    Dialog(
        onDismissRequest = { if (!mandatory) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !mandatory,
            dismissOnClickOutside = !mandatory,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 18.dp),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ViewerHeroMorphEmblem(
                    badgeSizeDp = 70,
                    color = accent.copy(alpha = 0.22f),
                    enabled = settings.loadingShapesOn,
                    shapeSet = settings.loadingShapeSet,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Text(
                    text = if (mandatory) "Update Required" else "Update Available",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Surface(shape = CircleShape, color = accent.copy(alpha = 0.16f)) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}  →  $targetLabel",
                        color = accent,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .padding(14.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = settings.updateNotes.ifBlank {
                                "A new version of Reels Po*N is ready. Complete the quick browser verification page on imayx.in to download the latest APK."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = AyXColors.TextSecondary,
                        )
                    }
                }
                Button(
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = if (accent == Color.White) Color(0xFF0A0D10) else Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    onClick = {
                        runCatching {
                            ctx.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(launchUrl))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                ) {
                    Text("Update Now (Browser)", fontWeight = FontWeight.Bold)
                }
                if (!mandatory) {
                    TextButton(onClick = onDismiss) {
                        Text("Later", color = AyXColors.TextSecondary)
                    }
                }
            }
        }
    }
}
