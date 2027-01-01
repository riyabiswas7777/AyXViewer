package ayx.viewer.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ayx.viewer.ad.ViewerUnlockStart
import ayx.viewer.ad.ViewerUnlockVerify
import ayx.viewer.data.models.ViewerSettings
import ayx.viewer.theme.AyXColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AdUnlockDialog(
    settings: ViewerSettings,
    onStartSession: suspend () -> ViewerUnlockStart,
    onVerifySession: suspend (String) -> ViewerUnlockVerify,
    onClearPending: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val steps = settings.stepDurations
    val stepsLabel = steps.joinToString(" → ") { "${it}s" }
    val totalSec = steps.sum()
    val rewardLabel = ViewerSettings.formatMinutes(settings.unlockMinutes)
    val pendingSid = settings.pendingSessionId

    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val activeNow = settings.isUnlocked(nowMs)
    val liveClock = settings.formatLiveCountdown(nowMs)
    val accent = MaterialTheme.colorScheme.primary

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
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
                    badgeSizeDp = 72,
                    color = accent.copy(alpha = 0.22f),
                    enabled = settings.loadingShapesOn,
                    shapeSet = settings.loadingShapeSet,
                    fast = busy,
                ) {
                    Icon(
                        imageVector = Icons.Filled.LockOpen,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Text(
                    text = "Ad Timer Unlock",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (activeNow && settings.adEnabled) {
                    Surface(shape = CircleShape, color = accent.copy(alpha = 0.16f)) {
                        Text(
                            text = "Live timer: $liveClock left",
                            color = accent,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${steps.size}-Step Browser Verification ($totalSec s)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Steps: $stepsLabel  ·  Reward: +$rewardLabel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AyXColors.TextSecondary,
                        )
                        Text(
                            text = if (settings.restoredFromPreviousInstall) {
                                "Previous install timer synced from server (${ViewerSettings.formatMinutes(settings.freeTrialMinutes)} trial once per device)."
                            } else {
                                "New install free time: ${ViewerSettings.formatMinutes(settings.freeTrialMinutes)} (server-managed)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                        )
                    }
                }
                Text(
                    text = statusText.ifBlank {
                        if (pendingSid.isNotBlank()) {
                            "Complete all ${steps.size} steps in your browser. Timer adds automatically once verified."
                        } else {
                            "Opens securely in your browser. Once all ${steps.size} steps finish, backend verifies & unlocks +$rewardLabel automatically."
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = if (statusText.startsWith("Unlocked")) AyXColors.Success else AyXColors.TextSecondary,
                )
                Button(
                    enabled = !busy,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = if (accent == Color.White) Color(0xFF0A0D10) else Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    onClick = {
                        scope.launch {
                            busy = true
                            if (pendingSid.isBlank()) {
                                val start = onStartSession()
                                if (start.ok) {
                                    statusText = "Browser opened — finish all ${start.stepDurations.size} steps and return here."
                                    runCatching {
                                        ctx.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(start.launchUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }.onFailure {
                                        statusText = "Could not open browser"
                                    }
                                } else {
                                    statusText = start.error
                                }
                            } else {
                                val res = onVerifySession(pendingSid)
                                statusText = res.message
                                if (res.verified) {
                                    busy = false
                                    onDismiss()
                                    return@launch
                                }
                            }
                            busy = false
                        }
                    },
                ) {
                    if (busy) {
                        ViewerLoadingIndicator(
                            size = 22.dp,
                            color = if (accent == Color.White) Color(0xFF0A0D10) else Color.White,
                            enabled = settings.loadingShapesOn,
                            shapeSet = settings.loadingShapeSet,
                        )
                    } else {
                        Text(
                            text = if (pendingSid.isBlank()) "Start ${steps.size}-Step Unlock" else "Verify & Unlock (+$rewardLabel)",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (pendingSid.isNotBlank()) {
                    TextButton(onClick = {
                        onClearPending()
                        statusText = ""
                    }) {
                        Text("Restart session")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = AyXColors.TextSecondary)
                }
            }
        }
    }
}
