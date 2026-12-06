package io.github.aizenprivai.glasscam.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** Line icons drawn on a 24-unit grid, in Glass Cam's own style. */
enum class IconKind {
    FLASH_OFF,
    FLASH_ON,
    FLASH_AUTO,
    LIVE,
    LIVE_OFF,
    TIMER,
    MOON,
    FILTERS,
    STABILIZATION,
    HDR,
    EXPOSURE,
    GUIDES,
    WRENCH,
    WATERMARK,
    INFO,
    GLASS,
    DOTS,
    SWITCH,
    CLOSE,
    PLUS,
    CHECK,
    ASPECT,
}

@Composable
fun GlassIcon(kind: IconKind, tint: Color, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 24f
        scale(s, s, pivot = Offset.Zero) { drawIcon(kind, tint) }
    }
}

private fun DrawScope.stroke(w: Float = 1.7f) =
    Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.drawIcon(kind: IconKind, c: Color) {
    when (kind) {
        IconKind.FLASH_OFF -> {
            drawPath(bolt(), c, style = stroke())
            drawLine(c, Offset(4f, 3.5f), Offset(20f, 20.5f), strokeWidth = 1.8f, cap = StrokeCap.Round)
        }
        IconKind.FLASH_ON -> drawPath(bolt(), c, style = Fill)
        IconKind.FLASH_AUTO -> {
            drawPath(bolt(), c, style = stroke())
            drawCircle(c, 2.6f, Offset(19.5f, 18.5f), style = stroke(1.4f))
        }
        IconKind.LIVE, IconKind.LIVE_OFF -> {
            drawCircle(c, 10f, Offset(12f, 12f), style = stroke(1.4f))
            drawCircle(c, 6.6f, Offset(12f, 12f), style = stroke(1.6f))
            drawCircle(c, 3f, Offset(12f, 12f))
            if (kind == IconKind.LIVE_OFF) {
                drawLine(c, Offset(3.5f, 3.5f), Offset(20.5f, 20.5f), strokeWidth = 1.8f, cap = StrokeCap.Round)
            }
        }
        IconKind.TIMER -> {
            drawCircle(c, 8.2f, Offset(12f, 13.2f), style = stroke())
            drawLine(c, Offset(12f, 13.2f), Offset(12f, 8.6f), strokeWidth = 1.7f, cap = StrokeCap.Round)
            drawLine(c, Offset(12f, 13.2f), Offset(15.2f, 15f), strokeWidth = 1.7f, cap = StrokeCap.Round)
            drawLine(c, Offset(9.5f, 2.6f), Offset(14.5f, 2.6f), strokeWidth = 1.7f, cap = StrokeCap.Round)
            drawLine(c, Offset(18.6f, 5.6f), Offset(20f, 7f), strokeWidth = 1.7f, cap = StrokeCap.Round)
        }
        IconKind.MOON -> {
            val p = Path().apply {
                moveTo(19.5f, 14.5f)
                cubicTo(15.2f, 16.2f, 9.6f, 12.6f, 10.2f, 7f)
                cubicTo(10.4f, 5.6f, 10.9f, 4.5f, 11.6f, 3.6f)
                cubicTo(6.8f, 4.2f, 3.6f, 8.6f, 4.2f, 13.4f)
                cubicTo(4.9f, 18.6f, 9.8f, 21.8f, 14.8f, 20.4f)
                cubicTo(16.8f, 19.8f, 18.5f, 18.4f, 19.5f, 14.5f)
                close()
            }
            drawPath(p, c, style = stroke())
        }
        IconKind.FILTERS -> {
            drawCircle(c, 5.6f, Offset(12f, 8f), style = stroke(1.5f))
            drawCircle(c, 5.6f, Offset(8.4f, 14.4f), style = stroke(1.5f))
            drawCircle(c, 5.6f, Offset(15.6f, 14.4f), style = stroke(1.5f))
        }
        IconKind.STABILIZATION -> {
            drawRoundRect(c, Offset(6f, 6f), Size(12f, 12f), CornerRadius(2.6f), style = stroke())
            drawLine(c, Offset(2.6f, 8f), Offset(2.6f, 16f), strokeWidth = 1.7f, cap = StrokeCap.Round)
            drawLine(c, Offset(21.4f, 8f), Offset(21.4f, 16f), strokeWidth = 1.7f, cap = StrokeCap.Round)
        }
        IconKind.HDR -> {
            drawRoundRect(c, Offset(2.5f, 6f), Size(19f, 12f), CornerRadius(3f), style = stroke(1.5f))
            // H
            drawLine(c, Offset(6f, 9f), Offset(6f, 15f), strokeWidth = 1.4f)
            drawLine(c, Offset(9f, 9f), Offset(9f, 15f), strokeWidth = 1.4f)
            drawLine(c, Offset(6f, 12f), Offset(9f, 12f), strokeWidth = 1.4f)
            // D
            val d = Path().apply {
                moveTo(11f, 9f); lineTo(12.4f, 9f); cubicTo(14.6f, 9f, 14.6f, 15f, 12.4f, 15f); lineTo(11f, 15f); close()
            }
            drawPath(d, c, style = stroke(1.4f))
            // R
            val r = Path().apply {
                moveTo(16f, 15f); lineTo(16f, 9f); lineTo(17.6f, 9f)
                cubicTo(19.4f, 9f, 19.4f, 12f, 17.6f, 12f); lineTo(16f, 12f)
                moveTo(17.4f, 12f); lineTo(19f, 15f)
            }
            drawPath(r, c, style = stroke(1.4f))
        }
        IconKind.EXPOSURE -> {
            drawCircle(c, 9.5f, Offset(12f, 12f), style = stroke(1.5f))
            drawLine(c, Offset(8.5f, 6.5f), Offset(8.5f, 11.5f), strokeWidth = 1.6f, cap = StrokeCap.Round)
            drawLine(c, Offset(6f, 9f), Offset(11f, 9f), strokeWidth = 1.6f, cap = StrokeCap.Round)
            drawLine(c, Offset(13f, 15f), Offset(18f, 15f), strokeWidth = 1.6f, cap = StrokeCap.Round)
            drawLine(c, Offset(17.5f, 5.5f), Offset(6.5f, 18.5f), strokeWidth = 1.2f, cap = StrokeCap.Round)
        }
        IconKind.GUIDES -> {
            drawRoundRect(c, Offset(3f, 3f), Size(18f, 18f), CornerRadius(3f), style = stroke(1.5f))
            for (k in 1..2) {
                val v = 3f + 6f * k
                drawLine(c, Offset(v, 3f), Offset(v, 21f), strokeWidth = 1.3f)
                drawLine(c, Offset(3f, v), Offset(21f, v), strokeWidth = 1.3f)
            }
        }
        IconKind.WRENCH -> {
            val p = Path().apply {
                moveTo(14.5f, 3.4f)
                cubicTo(17.6f, 2.6f, 20.9f, 5f, 20.7f, 8.4f)
                lineTo(18f, 8.6f); lineTo(16.4f, 7f); lineTo(16.6f, 4.4f)
                moveTo(20.6f, 8.6f)
                cubicTo(20.1f, 11.4f, 17f, 13.1f, 14.4f, 12f)
                lineTo(6.6f, 19.8f)
                cubicTo(5.7f, 20.7f, 4.2f, 20.7f, 3.4f, 19.8f)
                cubicTo(2.6f, 19f, 2.6f, 17.6f, 3.5f, 16.7f)
                lineTo(11.3f, 8.9f)
                cubicTo(10.4f, 6.4f, 11.8f, 4.1f, 14.5f, 3.4f)
            }
            drawPath(p, c, style = stroke(1.6f))
        }
        IconKind.WATERMARK -> {
            drawRoundRect(c, Offset(3f, 4.5f), Size(18f, 15f), CornerRadius(3f), style = stroke(1.5f))
            val m = Path().apply { moveTo(5f, 17.5f); lineTo(10f, 11.5f); lineTo(13.5f, 15f); lineTo(15.5f, 13f); lineTo(19f, 17.5f) }
            drawPath(m, c, style = stroke(1.5f))
            drawCircle(c, 1.6f, Offset(16f, 8.8f))
        }
        IconKind.INFO -> {
            drawCircle(c, 9.5f, Offset(12f, 12f), style = stroke(1.5f))
            drawLine(c, Offset(12f, 11f), Offset(12f, 16.8f), strokeWidth = 1.9f, cap = StrokeCap.Round)
            drawCircle(c, 1.2f, Offset(12f, 7.6f))
        }
        IconKind.GLASS -> {
            val drop = Path().apply {
                moveTo(12f, 2.8f)
                cubicTo(12f, 2.8f, 5.2f, 10.2f, 5.2f, 14.4f)
                cubicTo(5.2f, 18.2f, 8.3f, 21.2f, 12f, 21.2f)
                cubicTo(15.7f, 21.2f, 18.8f, 18.2f, 18.8f, 14.4f)
                cubicTo(18.8f, 10.2f, 12f, 2.8f, 12f, 2.8f)
                close()
            }
            drawPath(drop, c, style = stroke(1.6f))
            val shine = Path().apply { moveTo(9f, 14.6f); cubicTo(9f, 16.6f, 10.2f, 18f, 12f, 18.2f) }
            drawPath(shine, c, style = stroke(1.4f))
        }
        IconKind.DOTS -> {
            for (y in 0..2) for (x in 0..2) drawCircle(c, 1.7f, Offset(6f + 6f * x, 6f + 6f * y))
        }
        IconKind.SWITCH -> {
            val top = Path().apply {
                arcTo(androidx.compose.ui.geometry.Rect(5f, 5f, 19f, 19f), 200f, 150f, true)
            }
            val bottom = Path().apply {
                arcTo(androidx.compose.ui.geometry.Rect(5f, 5f, 19f, 19f), 20f, 150f, true)
            }
            drawPath(top, c, style = stroke(1.8f))
            drawPath(bottom, c, style = stroke(1.8f))
            arrowHead(c, angleDeg = 350f, Offset(18.9f, 10.8f))
            arrowHead(c, angleDeg = 170f, Offset(5.1f, 13.2f))
        }
        IconKind.CLOSE -> {
            drawLine(c, Offset(7f, 7f), Offset(17f, 17f), strokeWidth = 2f, cap = StrokeCap.Round)
            drawLine(c, Offset(17f, 7f), Offset(7f, 17f), strokeWidth = 2f, cap = StrokeCap.Round)
        }
        IconKind.PLUS -> {
            drawLine(c, Offset(12f, 5f), Offset(12f, 19f), strokeWidth = 2f, cap = StrokeCap.Round)
            drawLine(c, Offset(5f, 12f), Offset(19f, 12f), strokeWidth = 2f, cap = StrokeCap.Round)
        }
        IconKind.ASPECT -> {
            drawRoundRect(c, Offset(6.5f, 3f), Size(11f, 18f), CornerRadius(2.5f), style = stroke(1.6f))
            drawLine(c, Offset(3f, 7f), Offset(3f, 3f), strokeWidth = 1.5f, cap = StrokeCap.Round)
            drawLine(c, Offset(3f, 3f), Offset(4.5f, 3f), strokeWidth = 1.5f, cap = StrokeCap.Round)
            drawLine(c, Offset(21f, 17f), Offset(21f, 21f), strokeWidth = 1.5f, cap = StrokeCap.Round)
            drawLine(c, Offset(21f, 21f), Offset(19.5f, 21f), strokeWidth = 1.5f, cap = StrokeCap.Round)
        }
        IconKind.CHECK -> {
            val p = Path().apply { moveTo(5.5f, 12.5f); lineTo(10f, 17f); lineTo(18.5f, 7.5f) }
            drawPath(p, c, style = stroke(2.2f))
        }
    }
}

private fun bolt() = Path().apply {
    moveTo(13.5f, 2.5f)
    lineTo(5.5f, 13.5f)
    lineTo(11.2f, 13.5f)
    lineTo(10.2f, 21.5f)
    lineTo(18.5f, 10.2f)
    lineTo(12.6f, 10.2f)
    close()
}

private fun DrawScope.arrowHead(c: Color, angleDeg: Float, tip: Offset) {
    val a = Math.toRadians(angleDeg.toDouble())
    fun pt(delta: Double, len: Float) = Offset(
        tip.x - (cos(a + delta) * len).toFloat(),
        tip.y - (sin(a + delta) * len).toFloat(),
    )
    drawLine(c, tip, pt(0.6, 3.2f), strokeWidth = 1.8f, cap = StrokeCap.Round)
    drawLine(c, tip, pt(-0.6, 3.2f), strokeWidth = 1.8f, cap = StrokeCap.Round)
}
