package com.aurum.wealth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The Aurum "A" on a 108 by 108 grid: thin and heavy strokes, serifs, and a horizon for a crossbar. */
private const val MARK = "M52.4,29 L54.2,32.6 L40.6,72 L38.2,72 Z M52.4,29 L56.4,29 L71.2,72 L63.8,72 Z " +
    "M34,71.6 L45,71.6 L45,73 L34,73 Z M59.4,71.6 L75.4,71.6 L75.4,73 L59.4,73 Z M43.8,59.2 L61.6,59.2 L61.6,60.4 L43.8,60.4 Z"

private val LightGold = Color(0xFFEBD9AA)

/** A guilloche rosette, the engraving found on watch dials and banknotes. */
private fun rosette(center: Offset, radius: Float, petals: Int, curves: Int = 14): List<Path> = List(curves) { c ->
    val base = radius * (0.55f + 0.45f * c / curves)
    val phase = c * PI / curves * 2
    Path().apply {
        for (i in 0..360) {
            val t = i * PI / 180
            val r = base * (0.84 + 0.16 * cos(petals * t + phase))
            val x = center.x + (r * cos(t)).toFloat()
            val y = center.y + (r * sin(t)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

fun Modifier.aurumBackdrop(): Modifier = drawWithCache {
    val glow = Brush.radialGradient(
        listOf(Gold.Main.copy(alpha = 0.13f), Color.Transparent),
        center = Offset(size.width * 0.85f, size.height * 0.08f), radius = size.width * 0.9f
    )
    val top = rosette(Offset(size.width * 0.94f, size.height * 0.10f), size.width * 0.62f, 12)
    val bottom = rosette(Offset(size.width * 0.02f, size.height * 0.90f), size.width * 0.55f, 16)
    val hair = Stroke(width = 0.6.dp.toPx())
    onDrawBehind {
        drawRect(Ink.Base)
        drawRect(glow)
        clipRect {
            top.forEach { drawPath(it, Gold.Main, alpha = 0.10f, style = hair) }
            bottom.forEach { drawPath(it, Signal.Positive, alpha = 0.16f, style = hair) }
        }
    }
}

@Composable
fun LogoMark(modifier: Modifier, bezel: Boolean = false) {
    val mark = remember { PathParser().parsePathString(MARK).toPath() }
    Canvas(modifier) {
        val s = size.minDimension / 108f
        scale(s, s, pivot = Offset.Zero) {
            val centre = Offset(54f, 54f)
            if (bezel) for (k in 0 until 60) {
                val a = k * PI / 30
                val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
                drawLine(Gold.Main, centre + dir * (if (k % 5 == 0) 46.5f else 49f), centre + dir * 51f, strokeWidth = 0.5f, alpha = 0.7f)
            }
            drawCircle(Gold.Main, radius = 42f, center = centre, style = Stroke(0.9f))
            drawCircle(Gold.Main, radius = 39.5f, center = centre, alpha = 0.6f, style = Stroke(0.35f))
            drawPath(mark, Brush.linearGradient(listOf(LightGold, Gold.Main, Gold.Deep), start = Offset(34f, 29f), end = Offset(75f, 73f)))
        }
    }
}

@Composable
fun BrandHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LogoMark(Modifier.size(36.dp))
        Spacer(Modifier.width(12.dp))
        Text("AURUM", style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 5.sp), color = Ivory.Primary)
    }
}

/** A watch-style dial: sixty ticks, gold up to the progress made. */
@Composable
fun Dial(progress: Float, title: String, subtitle: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(232.dp)) {
            val radius = size.minDimension / 2
            val lit = progress.coerceIn(0f, 1f) * 60
            for (k in 0 until 60) {
                val a = -PI / 2 + k * PI / 30
                val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
                drawLine(
                    if (k < lit) Gold.Main else Ink.Hairline,
                    center + dir * (radius - 10.dp.toPx()), center + dir * radius, strokeWidth = 1.6.dp.toPx()
                )
            }
            drawCircle(Gold.Main, radius = radius - 17.dp.toPx(), center = center, alpha = 0.5f, style = Stroke(0.6.dp.toPx()))
        }
        Column(Modifier.width(176.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 30.sp, lineHeight = 34.sp), color = Ivory.Primary, textAlign = TextAlign.Center)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary, textAlign = TextAlign.Center)
        }
    }
}

private val mixColors = listOf(Gold.Main, Ivory.Primary, Signal.Positive, Gold.Deep, Ivory.Secondary, Signal.Watch)

@Composable
fun Dot(index: Int) = Box(Modifier.padding(end = 10.dp, top = 6.dp).size(7.dp).background(mixColors[index % mixColors.size]))

@Composable
fun AllocationBar(weights: List<Float>) {
    Canvas(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(6.dp)) {
        val total = weights.sum()
        if (total <= 0f) return@Canvas
        var x = 0f
        val gap = 2.dp.toPx()
        weights.forEachIndexed { i, w ->
            val width = size.width * w / total
            drawRect(mixColors[i % mixColors.size], Offset(x, 0f), Size((width - gap).coerceAtLeast(0f), size.height))
            x += width
        }
    }
}

private val tabPaths = listOf(
    "M3,11 L12,3 L21,11 M5,10 L5,21 L19,21 L19,10",
    "M4,8 L18,8 L14,4 M20,16 L6,16 L10,20",
    "M12,3 A9,9 0 1,1 11.9,3 M12,7 L12,12 L16,14",
    "M5,20 L5,12 M12,20 L12,5 M19,20 L19,9",
    "M4,4 L20,4 L20,20 L4,20 Z M12,9 A3,3 0 1,1 11.9,9 M12,6.5 L12,9 M12,15 L12,17.5"
)

@Composable
fun TabIcon(index: Int, color: Color) {
    val path = remember(index) { PathParser().parsePathString(tabPaths[index]).toPath() }
    Canvas(Modifier.size(24.dp)) {
        val s = size.minDimension / 24f
        scale(s, s, pivot = Offset.Zero) { drawPath(path, color, style = Stroke(1.25f)) }
    }
}
