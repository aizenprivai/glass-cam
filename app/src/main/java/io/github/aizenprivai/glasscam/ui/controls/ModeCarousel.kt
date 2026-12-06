package io.github.aizenprivai.glasscam.ui.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aizenprivai.glasscam.model.CaptureMode
import io.github.aizenprivai.glasscam.ui.glass.Glass
import io.github.aizenprivai.glasscam.ui.glass.LensState
import io.github.aizenprivai.glasscam.ui.glass.LiquidLensHost
import io.github.aizenprivai.glasscam.ui.glass.glass
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val LabelStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
private val Gap = 22.dp
private val PillShape = RoundedCornerShape(50)

/**
 * The mode carousel: a Liquid Glass pill of mode names. The selected mode sits centred in a
 * brighter glass sub-pill, in amber. Swipe to scroll through modes — a glass lens follows the
 * finger, magnifying the labels under it — and release to snap to the nearest one. Tap a name
 * to select it.
 */
@Composable
fun ModeCarousel(
    selected: CaptureMode,
    onSelect: (CaptureMode) -> Unit,
    haptics: Haptics,
    modifier: Modifier = Modifier,
) {
    val modes = CaptureMode.entries
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val gapPx = with(density) { Gap.toPx() }
    val widths = remember(measurer) { modes.map { measurer.measure(it.label, LabelStyle).size.width.toFloat() } }
    val centers = remember(widths) {
        var x = 0f
        widths.map { w ->
            val c = x + w / 2
            x += w + gapPx
            c
        }
    }
    val drag = remember { Animatable(0f) }
    val lensX = remember { Animatable(0f) }
    val lensPresence = remember { Animatable(0f) }
    var nearest by remember { mutableIntStateOf(selected.ordinal) }
    var dragging by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentSelected by rememberUpdatedState(selected)

    BoxWithConstraints(modifier.height(50.dp).glass(PillShape).clip(PillShape).testTag("mode_carousel")) {
        val widthPx = with(density) { maxWidth.toPx() }
        val mid = widthPx / 2
        fun base(index: Int) = mid - centers[index]
        val shift = base(selected.ordinal) + drag.value
        val nearestNow = centers.indices.minBy { abs(centers[it] + shift - mid) }
        LaunchedEffect(nearestNow) {
            if (nearestNow != nearest) {
                nearest = nearestNow
                if (dragging) haptics.segment()
            }
        }
        if (!dragging && !drag.isRunning) nearest = selected.ordinal

        fun select(index: Int, lensFrom: Float?) {
            val old = shift
            val target = modes[index]
            if (target != currentSelected) {
                haptics.segment()
                onSelect(target)
            }
            scope.launch {
                drag.snapTo(old - base(index))
                drag.animateTo(0f, Glass.panelSpring())
            }
            if (lensFrom != null) {
                scope.launch {
                    lensX.snapTo(lensFrom)
                    lensPresence.animateTo(1f, Glass.lensSpring())
                    lensX.animateTo(mid, Glass.lensSpring())
                    lensPresence.animateTo(0f, Glass.panelSpring())
                }
            }
        }

        val pillWidth by animateDpAsState(
            with(density) { (widths[nearest] + gapPx * 0.9f).toDp() },
            Glass.panelSpring(),
            label = "pillWidth",
        )
        val lensHeightPx = with(density) { 44.dp.toPx() }
        val lens = LensState(
            center = Offset(lensX.value, with(density) { 25.dp.toPx() }),
            size = Size(with(density) { pillWidth.toPx() } + 10f, lensHeightPx),
            presence = lensPresence.value,
        )

        LiquidLensHost(
            lens = lens,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(widthPx) {
                    detectTapGestures { pos ->
                        val s = base(currentSelected.ordinal)
                        val index = centers.indices.minBy { abs(centers[it] + s - pos.x) }
                        select(index, pos.x)
                    }
                }
                .pointerInput(widthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { pos ->
                            dragging = true
                            // The drop rises where the finger lands, then flows to the centre,
                            // where the selected mode is: it stays there while the modes slide.
                            scope.launch {
                                lensX.snapTo(pos.x)
                                lensX.animateTo(mid, Glass.lensSpring())
                            }
                            scope.launch { lensPresence.animateTo(1f, Glass.lensSpring()) }
                        },
                        onDragEnd = {
                            dragging = false
                            val s = base(currentSelected.ordinal) + drag.value
                            val index = centers.indices.minBy { abs(centers[it] + s - mid) }
                            select(index, null)
                            scope.launch {
                                lensX.animateTo(mid, Glass.lensSpring())
                            }
                            scope.launch { lensPresence.animateTo(0f, Glass.panelSpring()) }
                        },
                        onDragCancel = {
                            dragging = false
                            scope.launch { drag.animateTo(0f, Glass.panelSpring()) }
                            scope.launch { lensPresence.animateTo(0f, Glass.panelSpring()) }
                        },
                    ) { change, dx ->
                        change.consume()
                        val minDrag = mid - centers.last() - base(currentSelected.ordinal) - gapPx
                        val maxDrag = mid - centers.first() - base(currentSelected.ordinal) + gapPx
                        scope.launch { drag.snapTo((drag.value + dx).coerceIn(minDrag, maxDrag)) }
                    }
                },
        ) {
            // Selected sub-pill, fixed in the middle. It fades out while the lens is up, so the
            // lens takes its place instead of showing a second outline (and a magnified copy).
            Box(
                Modifier
                    .align(Alignment.Center)
                    .width(pillWidth)
                    .height(38.dp)
                    .graphicsLayer { alpha = 1f - lensPresence.value.coerceIn(0f, 1f) }
                    .glass(PillShape, tint = 0.5f, rim = 1.5f),
            )
            modes.forEachIndexed { i, mode ->
                val color by animateColorAsState(
                    if (i == nearest) Glass.Accent else Glass.Text.copy(alpha = 0.92f),
                    label = "modeColor",
                )
                val x = centers[i] + shift - widths[i] / 2
                Text(
                    mode.label,
                    style = LabelStyle.copy(color = color),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset(x.roundToInt(), 0) }
                        .testTag("mode_${mode.name}"),
                )
            }
        }
    }
}
