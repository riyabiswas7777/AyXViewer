package ayx.viewer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ayx.viewer.R
import ayx.viewer.theme.AyXColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AyXViewerSplash(
    accent: Color = AyXColors.Accent,
    onFinished: () -> Unit,
) {
    val reveal = remember { Animatable(0f) }
    val halo = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val ease = CubicBezierEasing(0.18f, 0.90f, 0.25f, 1f)
        launch { reveal.animateTo(1f, tween(680, easing = ease)) }
        delay(180L)
        launch { halo.animateTo(1f, tween(620, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f))) }
        delay(560L)
        exit.animateTo(1f, tween(280, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val e = exit.value
                alpha = (1f - e).coerceIn(0f, 1f)
                val sc = 1f + 0.06f * e
                scaleX = sc
                scaleY = sc
            }
            .background(Color(0xFF000000)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val r = reveal.value
            val h = halo.value
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.22f * r), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = size.minDimension * 0.5f,
                ),
                radius = size.minDimension * 0.5f,
                center = Offset(cx, cy),
            )
            if (h > 0.01f && h < 0.99f) {
                drawCircle(
                    color = accent.copy(alpha = (1f - h) * 0.42f),
                    radius = size.minDimension * (0.14f + 0.34f * h),
                    center = Offset(cx, cy),
                    style = Stroke(width = (3f * (1f - h) + 0.8f) * density),
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                val r = reveal.value
                alpha = r
                val sc = 0.88f + 0.12f * r
                scaleX = sc
                scaleY = sc
            },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_brand_mark),
                contentDescription = "Reels Po*N",
                tint = Color.Unspecified,
                modifier = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Reels Po*N",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "18+ Multi-Source Player",
                color = AyXColors.TextSecondary,
                fontSize = 12.sp,
            )
        }
    }
}
