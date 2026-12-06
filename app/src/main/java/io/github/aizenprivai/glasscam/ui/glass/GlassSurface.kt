package io.github.aizenprivai.glasscam.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import io.github.aizenprivai.glasscam.model.GlassSettings

/** The user's glass settings (GLASS tile), read by every glass surface. */
val LocalGlassSettings = staticCompositionLocalOf { GlassSettings() }

/**
 * Liquid Glass material: the blurred backdrop clipped to [shape], a dark translucent tint, a
 * soft light falling from the top and a thin specular rim that is brightest at the top-left and
 * bottom-right, like light caught on the edge of a glass slab.
 *
 * [tint] scales the darkness (1 = default); [rim] scales the rim brightness; [accent] tints
 * the glass and rim for active elements.
 */
fun Modifier.glass(
    shape: Shape,
    tint: Float = 1f,
    rim: Float = 1f,
    accent: Color? = null,
): Modifier = composed {
    val backdrop = LocalBackdrop.current
    val settings = LocalGlassSettings.current
    var position by remember { mutableStateOf(Offset.Zero) }
    this
        .onGloballyPositioned { position = it.positionInRoot() }
        .drawBehind {
            val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
            clipPath(path) {
                if (backdrop != null) {
                    val offset = backdrop.sourceOffset - position
                    translate(offset.x, offset.y) { drawLayer(backdrop.blurred) }
                }
                val alpha = (settings.tint * tint).coerceIn(0f, 0.95f) + if (backdrop == null) 0.2f else 0f
                drawRect(Glass.Tint.copy(alpha = alpha.coerceAtMost(0.95f)))
                if (accent != null) drawRect(accent.copy(alpha = 0.16f))
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.10f),
                        0.45f to Color.White.copy(alpha = 0.02f),
                        1f to Color.Transparent,
                    ),
                )
            }
            drawSpecularRim(path, rim, accent)
        }
}

/** The thin bright edge of a glass element. */
fun DrawScope.drawSpecularRim(path: Path, strength: Float = 1f, accent: Color? = null) {
    val base = accent ?: Color.White
    val brush = Brush.linearGradient(
        0f to base.copy(alpha = (0.62f * strength).coerceAtMost(1f)),
        0.35f to base.copy(alpha = 0.10f * strength),
        0.65f to base.copy(alpha = 0.06f * strength),
        1f to base.copy(alpha = (0.38f * strength).coerceAtMost(1f)),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    drawPath(path, brush, style = Stroke(width = 1.2.dp.toPx()))
}

/** A glass container. */
@Composable
fun GlassBox(
    modifier: Modifier = Modifier,
    shape: Shape,
    tint: Float = 1f,
    accent: Color? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(shape, tint = tint, accent = accent), contentAlignment = contentAlignment, content = content)
}

/** A round glass button background. */
@Composable
fun GlassCircle(modifier: Modifier = Modifier, accent: Color? = null, content: @Composable BoxScope.() -> Unit) {
    GlassBox(modifier, CircleShape, accent = accent, content = content)
}
