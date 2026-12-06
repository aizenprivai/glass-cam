package io.github.aizenprivai.glasscam.ui.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Where the liquid lens is and how much of it shows. [center] is in the host's coordinates;
 * [presence] 0..1 drives its size and opacity (animate it with a spring).
 */
data class LensState(val center: Offset, val size: Size, val presence: Float, val cornerFraction: Float = 1f)

/**
 * A container whose content can be looked at through a moving drop of liquid glass.
 *
 * The content is recorded into a layer and drawn normally; inside the lens it is drawn again
 * magnified by [magnification], over the blurred backdrop, with a bright rim and an inner glow.
 * On Android 13+ an AGSL shader bends the picture near the lens edge and splits colours
 * slightly, like light refracted by a thick drop; on Android 12 the lens magnifies without the
 * edge distortion.
 */
@Composable
fun LiquidLensHost(
    lens: LensState?,
    modifier: Modifier = Modifier,
    magnification: Float = 1.22f,
    content: @Composable BoxScope.() -> Unit,
) {
    val settings = LocalGlassSettings.current
    val backdrop = LocalBackdrop.current
    val contentLayer = rememberGraphicsLayer()
    val lensLayer = rememberGraphicsLayer()
    val refraction = remember { if (Build.VERSION.SDK_INT >= 33) Refraction() else null }
    var position by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier
            .onGloballyPositioned { position = it.positionInRoot() }
            .drawWithContent {
                contentLayer.record { this@drawWithContent.drawContent() }
                drawLayer(contentLayer)
                val l = lens ?: return@drawWithContent
                if (!settings.lens || l.presence <= 0.01f) return@drawWithContent

                val grow = 0.75f + 0.25f * l.presence
                val w = l.size.width * grow
                val h = l.size.height * grow
                val rect = Rect(l.center.x - w / 2, l.center.y - h / 2, l.center.x + w / 2, l.center.y + h / 2)
                val corner = CornerRadius(h / 2 * l.cornerFraction)
                val local = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, Size(w, h)), corner)) }
                val pathInHost = Path().apply { addRoundRect(RoundRect(rect, corner)) }
                val intSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))

                if (Build.VERSION.SDK_INT >= 33) refraction?.apply(lensLayer, w, h)
                lensLayer.alpha = l.presence.coerceIn(0f, 1f)
                lensLayer.record(intSize) {
                    clipPath(local) {
                        if (backdrop != null) {
                            val o = backdrop.sourceOffset - position - rect.topLeft
                            translate(o.x, o.y) { drawLayer(backdrop.blurred) }
                        }
                        drawRect(Glass.Tint.copy(alpha = 0.18f))
                        translate(-rect.left, -rect.top) {
                            scale(magnification, magnification, pivot = l.center) { drawLayer(contentLayer) }
                        }
                        drawRect(
                            Brush.radialGradient(
                                0f to Color.White.copy(alpha = 0.16f),
                                0.7f to Color.Transparent,
                                center = Offset(w * 0.35f, h * 0.2f),
                                radius = maxOf(w, h),
                            ),
                        )
                    }
                }
                translate(rect.left, rect.top) { drawLayer(lensLayer) }

                // Rim: bright specular edge plus a faint outer glow.
                val a = l.presence
                drawPath(
                    pathInHost,
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.85f * a),
                        0.5f to Color.White.copy(alpha = 0.18f * a),
                        1f to Color.White.copy(alpha = 0.6f * a),
                        start = rect.topLeft,
                        end = rect.bottomRight,
                    ),
                    style = Stroke(1.6.dp.toPx()),
                )
                drawPath(pathInHost, Color.White.copy(alpha = 0.08f * a), style = Stroke(6.dp.toPx()))
            },
        content = content,
    )
}

/** AGSL edge refraction with a little chromatic dispersion (Android 13+). */
@RequiresApi(33)
private class Refraction {
    private val shader = RuntimeShader(
        """
        uniform shader content;
        uniform float2 size;
        half4 main(float2 p) {
            float2 c = size * 0.5;
            float2 d = (p - c) / c;
            float r = length(d);
            float bend = smoothstep(0.55, 1.0, r) * 0.22;
            float2 base = c + (p - c) * (1.0 - bend);
            float2 dir = (p - c) * bend * bend * 0.06;
            half4 col = content.eval(base);
            half rr = content.eval(base + dir).r;
            half bb = content.eval(base - dir).b;
            return half4(rr, col.g, bb, col.a);
        }
        """.trimIndent(),
    )
    private var w = -1f
    private var h = -1f

    fun apply(layer: androidx.compose.ui.graphics.layer.GraphicsLayer, width: Float, height: Float) {
        if (width == w && height == h) return
        w = width
        h = height
        shader.setFloatUniform("size", width, height)
        layer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}
