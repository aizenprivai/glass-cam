package io.github.aizenprivai.glasscam.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize

/**
 * The picture behind the glass: the camera viewfinder is recorded into [source] each time it
 * draws, and [blurred] draws that same layer through a blur. Glass surfaces draw [blurred]
 * (or [source], for the magnifying lens) offset to their own position, so they show a frosted
 * view of whatever is behind them — the equivalent of CSS `backdrop-filter: blur()`.
 *
 * Layers are display-list references: when the camera frame changes, every glass surface
 * shows the new picture without being redrawn itself.
 */
@Stable
class Backdrop internal constructor(val source: GraphicsLayer, val blurred: GraphicsLayer) {
    var sourceOffset by mutableStateOf(Offset.Zero)
        internal set
    var sourceSize by mutableStateOf(IntSize.Zero)
        internal set

    /** Blur radius in pixels. */
    var blurRadius by mutableFloatStateOf(60f)

    internal var appliedRadius = -1f
}

/** The backdrop glass surfaces sample; null draws plain tinted glass (tests, previews). */
val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun rememberBackdrop(): Backdrop {
    val source = rememberGraphicsLayer()
    val blurred = rememberGraphicsLayer()
    return remember(source, blurred) { Backdrop(source, blurred) }
}

/** Records this element's drawing as the [backdrop] for glass surfaces. */
fun Modifier.backdropSource(backdrop: Backdrop): Modifier = this
    .onGloballyPositioned {
        backdrop.sourceOffset = it.positionInRoot()
        backdrop.sourceSize = it.size
    }
    .drawWithContent {
        val source = backdrop.source
        source.record { this@drawWithContent.drawContent() }
        drawLayer(source)
        val radius = backdrop.blurRadius
        if (radius != backdrop.appliedRadius) {
            backdrop.blurred.renderEffect = if (radius > 0.5f) BlurEffect(radius, radius, TileMode.Clamp) else null
            backdrop.appliedRadius = radius
        }
        backdrop.blurred.record { drawLayer(source) }
    }
