package ayx.viewer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

enum class ViewerBadgeShape {
    CLOVER_4, COOKIE_4, COOKIE_6, COOKIE_9, COOKIE_12, FLOWER, PENTAGON, SUNNY, SOFT_BURST,
}

private fun polarOutline(size: Size, lobes: Int, amp: Double, power: Double = 1.0, base: Double = 0.86, rotDeg: Double = -90.0): Path {
    val samples = 64
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val radius = size.minDimension * 0.5f
    val p = Path()
    for (i in 0 until samples) {
        val raw = 2.0 * PI * i / samples
        val a = raw - Math.toRadians(rotDeg)
        val w = 0.5 + 0.5 * cos(lobes * a)
        val s = if (power == 1.0) w else w.pow(power)
        val r = (base + amp * (s * 2.0 - 1.0)).toFloat() * radius
        val x = cx + (cos(raw) * r).toFloat()
        val y = cy + (sin(raw) * r).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return p
}

private fun polygonOutline(size: Size, sides: Int, roundness: Double = 0.24): Path {
    val samples = 60
    val sector = 2.0 * PI / sides
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val radius = size.minDimension * 0.5f
    val p = Path()
    for (i in 0 until samples) {
        val raw = 2.0 * PI * i / samples
        val a = ((raw + Math.toRadians(90.0)) % (2.0 * PI) + 2.0 * PI) % (2.0 * PI)
        val local = (a % sector) - sector * 0.5
        val polyR = cos(sector * 0.5) / cos(local).coerceAtLeast(0.2)
        val r = (polyR * (1.0 - roundness) + 0.90 * roundness).toFloat().coerceIn(0.45f, 1f) * radius
        val x = cx + (cos(raw) * r).toFloat()
        val y = cy + (sin(raw) * r).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return p
}

fun viewerBadgeShape(kind: ViewerBadgeShape): Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = when (kind) {
            ViewerBadgeShape.CLOVER_4 -> polarOutline(size, 4, 0.17, 0.78, 0.80, -45.0)
            ViewerBadgeShape.COOKIE_4 -> polarOutline(size, 4, 0.12, 0.72, 0.84, -45.0)
            ViewerBadgeShape.COOKIE_6 -> polarOutline(size, 6, 0.10, 0.85, 0.86)
            ViewerBadgeShape.COOKIE_9 -> polarOutline(size, 9, 0.09, 0.95, 0.86)
            ViewerBadgeShape.COOKIE_12 -> polarOutline(size, 12, 0.08, 1.0, 0.87)
            ViewerBadgeShape.FLOWER -> polarOutline(size, 8, 0.16, 0.68, 0.82)
            ViewerBadgeShape.PENTAGON -> polygonOutline(size, 5, 0.28)
            ViewerBadgeShape.SUNNY -> polarOutline(size, 8, 0.13, 1.25, 0.85)
            ViewerBadgeShape.SOFT_BURST -> polarOutline(size, 10, 0.15, 1.45, 0.82)
        }
        return Outline.Generic(path)
    }
}

object ViewerLoadingShapes {
    private const val SAMPLES = 72
    val names = listOf("Material", "Flowers", "Cookies", "Hearts", "Stars", "Geometry", "Ghosts", "Surprise")

    private fun sample(fn: (Double) -> Float): FloatArray = FloatArray(SAMPLES) { i -> fn(2.0 * PI * i / SAMPLES) }
    private fun polarWave(lobes: Int, amp: Double, power: Double = 1.0, base: Double = 0.86): FloatArray = sample { raw ->
        val w = 0.5 + 0.5 * cos(lobes * (raw + PI / 2.0))
        (base + amp * ((if (power == 1.0) w else w.pow(power)) * 2.0 - 1.0)).toFloat()
    }
    private fun superellipse(n: Double): FloatArray = sample { raw ->
        val d = (abs(cos(raw)).pow(n) + abs(sin(raw)).pow(n)).pow(1.0 / n)
        (1.0 / d.coerceAtLeast(1e-4)).toFloat().coerceIn(0.45f, 1.05f)
    }

    private val sets: List<List<FloatArray>> = listOf(
        listOf(polarWave(4, 0.16), superellipse(4.0), polarWave(8, 0.12)),
        listOf(polarWave(6, 0.17, 0.72), polarWave(8, 0.16, 0.68), polarWave(5, 0.18, 0.75)),
        listOf(polarWave(6, 0.10, 0.90), polarWave(9, 0.09, 0.95), polarWave(12, 0.08, 1.0)),
        listOf(polarWave(2, 0.18, 0.65), polarWave(4, 0.14, 0.75), superellipse(2.0)),
        listOf(polarWave(5, 0.22, 1.45), polarWave(8, 0.18, 1.35), polarWave(10, 0.14, 1.30)),
        listOf(superellipse(5.0), polarWave(3, 0.18, 0.8), superellipse(2.6)),
        listOf(polarWave(4, 0.12, 1.2), polarWave(6, 0.13, 1.1), polarWave(4, 0.09, 0.75)),
        listOf(polarWave(7, 0.14, 1.1), superellipse(3.6), polarWave(10, 0.15, 1.3)),
    )

    fun radiiAt(setIdx: Int, tMs: Long, fast: Boolean = false): Pair<FloatArray, Float> {
        val list = sets[setIdx.coerceIn(0, sets.lastIndex)]
        val interval = if (fast) 420.0 else 720.0
        val phase = tMs / interval
        val i0 = phase.toInt() % list.size
        val i1 = (i0 + 1) % list.size
        val frac = (phase - phase.toInt()).toFloat()
        val smooth = 1f - exp(-7.5f * frac).toFloat()
        val a = list[i0]
        val b = list[i1]
        val out = FloatArray(SAMPLES) { i -> a[i] + (b[i] - a[i]) * smooth }
        val rotDeg = ((tMs % 4666L) / 4666f) * 360f
        return out to rotDeg
    }
}

@Composable
fun ViewerHeroMorphEmblem(
    badgeSizeDp: Int,
    color: Color,
    enabled: Boolean = true,
    shapeSet: Int = 0,
    fast: Boolean = false,
    content: @Composable () -> Unit,
) {
    var tMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(enabled, fast) {
        if (!enabled) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis { now -> tMs = now - start }
        }
    }
    Box(
        modifier = Modifier.size(badgeSizeDp.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(badgeSizeDp.dp)) {
            if (!enabled) {
                drawCircle(color = color)
                return@Canvas
            }
            val (radii, rotDeg) = ViewerLoadingShapes.radiiAt(shapeSet, tMs, fast)
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val maxR = size.minDimension * 0.5f
            val rotRad = Math.toRadians(rotDeg.toDouble())
            val p = Path()
            for (i in radii.indices) {
                val a = (2.0 * PI * i / radii.size) + rotRad
                val r = radii[i] * maxR
                val x = cx + (cos(a) * r).toFloat()
                val y = cy + (sin(a) * r).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, color = color)
        }
        content()
    }
}

@Composable
fun ViewerLoadingIndicator(
    size: Dp = 24.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    shapeSet: Int = 0,
) {
    if (!enabled) {
        CircularProgressIndicator(modifier = Modifier.size(size), color = color, strokeWidth = 2.5.dp)
        return
    }
    ViewerHeroMorphEmblem(
        badgeSizeDp = size.value.toInt().coerceAtLeast(18),
        color = color,
        enabled = true,
        shapeSet = shapeSet,
        fast = true,
    ) {}
}
