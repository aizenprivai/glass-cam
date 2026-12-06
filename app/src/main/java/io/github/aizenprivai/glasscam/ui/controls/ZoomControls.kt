package io.github.aizenprivai.glasscam.ui.controls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.ZoomMath
import io.github.aizenprivai.glasscam.ui.glass.Glass
import io.github.aizenprivai.glasscam.ui.glass.glass
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The quick zoom stops (0.7 · 1× · 2 · 3 · 5). Tap a stop to jump to it; long-press or drag
 * sideways to open the zoom wheel. The stop nearest the current zoom sits in a dark glass
 * circle and shows the exact value in amber.
 */
@Composable
fun ZoomPresets(
    state: CameraUiState,
    onPreset: (Float) -> Unit,
    onOpenWheel: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presets = ZoomMath.PRESETS.filter { it >= state.minZoom - 0.05f && it <= state.maxZoom + 0.05f }
    val active = ZoomMath.nearestPreset(state.zoom, presets.ifEmpty { listOf(1f) })
    val itemWidth = 46.dp
    val itemPx = with(LocalDensity.current) { itemWidth.toPx() }
    val currentPresets by rememberUpdatedState(presets)
    Row(
        modifier
            .glass(RoundedCornerShape(50), tint = 0.8f)
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .testTag("zoom_presets")
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { pos ->
                        val index = (pos.x / itemPx).toInt().coerceIn(0, currentPresets.lastIndex)
                        onPreset(currentPresets[index])
                    },
                    onLongPress = { onOpenWheel() },
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { onOpenWheel() },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                ) { change, amount ->
                    change.consume()
                    onDrag(amount)
                }
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        presets.forEach { preset ->
            val isActive = preset == active
            Box(Modifier.width(itemWidth).height(44.dp), contentAlignment = Alignment.Center) {
                if (isActive) {
                    Box(Modifier.size(40.dp).glass(CircleShape, tint = 1.6f), contentAlignment = Alignment.Center) {
                        Text(
                            ZoomMath.zoomLabel(state.zoom).let { if (state.zoom < 1f) it.removePrefix("0") else it },
                            style = TextStyle(color = Glass.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                } else {
                    Text(
                        ZoomMath.presetLabel(preset, false),
                        style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
}

/**
 * The zoom wheel: a large disc of dark glass whose top arc carries the graduations. The fixed
 * amber triangle marks the current zoom, shown below it with the 35 mm equivalent focal length.
 * Dragging sideways turns the wheel; each graduation that passes gives a haptic tick.
 */
@Composable
fun ZoomWheel(
    state: CameraUiState,
    haptics: Haptics,
    onZoom: (Float) -> Unit,
    onInteract: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 220.dp,
) {
    val measurer = rememberTextMeasurer()
    val ticks = remember(state.minZoom, state.maxZoom) { ticksFor(state.minZoom, state.maxZoom) }
    var lastTick by remember { mutableIntStateOf(-1) }
    val tickIndex = ticks.indexOfLast { it <= state.zoom + 1e-4f }
    LaunchedEffect(tickIndex) {
        if (lastTick != -1 && tickIndex != lastTick) haptics.tick()
        lastTick = tickIndex
    }
    val currentState by rememberUpdatedState(state)

    BoxWithConstraints(modifier.fillMaxWidth().height(height).clipToBounds().testTag("zoom_wheel")) {
        val density = LocalDensity.current
        val width = maxWidth
        val radius = width * 0.92f
        val top = 26.dp
        val radiusPx = with(density) { radius.toPx() }
        val pxPerDoubling = (radiusPx * DEG_PER_DOUBLING * PI / 180).toFloat()

        // The disc is wider than the screen: place it centred, its top edge [top] below ours.
        Box(
            Modifier
                .layout { measurable, _ ->
                    val d = (radius * 2).roundToPx()
                    val placeable = measurable.measure(Constraints.fixed(d, d))
                    layout(width.roundToPx(), height.roundToPx()) {
                        placeable.place((width.roundToPx() - d) / 2, top.roundToPx())
                    }
                }
                .glass(CircleShape, tint = 1.55f),
        )
        Canvas(
            Modifier.fillMaxSize().pointerInput(pxPerDoubling) {
                detectHorizontalDragGestures(onDragEnd = onInteract, onDragCancel = onInteract) { change, dx ->
                    change.consume()
                    val s = currentState
                    onZoom(ZoomMath.dragZoom(s.zoom, dx, pxPerDoubling, s.minZoom, s.maxZoom))
                    onInteract()
                }
            },
        ) {
            val cx = size.width / 2
            val cy = top.toPx() + radiusPx
            drawTicks(ticks, state.zoom, cx, cy, radiusPx, measurer)
            // Fixed marker.
            val t = top.toPx()
            val tri = Path().apply {
                moveTo(cx - 5.dp.toPx(), t - 9.dp.toPx())
                lineTo(cx + 5.dp.toPx(), t - 9.dp.toPx())
                lineTo(cx, t - 1.dp.toPx())
                close()
            }
            drawPath(tri, Glass.Accent)
        }
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = top + 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                ZoomMath.zoomLabel(state.zoom),
                style = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                "${ZoomMath.focalMm(state.zoom, state.baseFocalMm)}MM",
                style = TextStyle(color = Glass.TextDim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

private const val DEG_PER_DOUBLING = 30.0

private fun DrawScope.drawTicks(
    ticks: List<Float>,
    zoom: Float,
    cx: Float,
    cy: Float,
    radius: Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
) {
    val base = ln(zoom) / ln(2f)
    for (z in ticks) {
        val deg = ((ln(z) / ln(2f)) - base) * DEG_PER_DOUBLING
        if (deg < -78 || deg > 78) continue
        val a = deg * PI / 180
        val major = isMajor(z)
        val outer = radius - 6.dp.toPx()
        val inner = outer - (if (major) 13.dp else 7.dp).toPx()
        fun at(r: Float) = Offset(cx + (sin(a) * r).toFloat(), cy - (cos(a) * r).toFloat())
        val fade = (1f - (kotlin.math.abs(deg) / 80f).toFloat()).coerceIn(0.15f, 1f)
        drawLine(
            Color.White.copy(alpha = (if (major) 0.95f else 0.5f) * fade),
            at(outer),
            at(inner),
            strokeWidth = (if (major) 1.6.dp else 1.dp).toPx(),
            cap = StrokeCap.Round,
        )
        if (major) {
            val label = if (z < 1f) ZoomMath.presetLabel(z, false) else z.roundToInt().toString()
            val layout = measurer.measure(label, TextStyle(color = Color.White.copy(alpha = 0.85f * fade), fontSize = 11.sp, fontWeight = FontWeight.SemiBold))
            val p = at(inner - 12.dp.toPx())
            drawText(layout, topLeft = Offset(p.x - layout.size.width / 2, p.y - layout.size.height / 2))
        }
    }
}

private fun isMajor(z: Float): Boolean {
    val majors = listOf(0.5f, 0.6f, 0.7f, 1f, 2f, 3f, 5f, 10f, 15f, 20f, 30f, 50f, 100f)
    return majors.any { kotlin.math.abs(it - z) < 1e-3f }
}

/** Graduation values between [min] and [max]: finer at low zoom, coarser at high zoom. */
internal fun ticksFor(min: Float, max: Float): List<Float> {
    val out = mutableListOf<Float>()
    var z = (kotlin.math.ceil(min * 10) / 10f)
    while (z <= max + 1e-4f) {
        out += (z * 100).roundToInt() / 100f
        z += when {
            z < 2f - 1e-4f -> 0.1f
            z < 5f - 1e-4f -> 0.25f
            z < 10f - 1e-4f -> 0.5f
            else -> 1f
        }
    }
    if (out.none { kotlin.math.abs(it - min) < 0.02f }) out.add(0, min)
    return out
}
