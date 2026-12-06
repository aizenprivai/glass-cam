package io.github.aizenprivai.glasscam.ui.panels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import io.github.aizenprivai.glasscam.ui.glass.LocalBackdrop
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aizenprivai.glasscam.ui.controls.capsStyle
import io.github.aizenprivai.glasscam.ui.controls.plainClickable
import io.github.aizenprivai.glasscam.ui.glass.Glass
import io.github.aizenprivai.glasscam.ui.glass.GlassCircle
import io.github.aizenprivai.glasscam.ui.glass.glass
import io.github.aizenprivai.glasscam.ui.icons.GlassIcon
import io.github.aizenprivai.glasscam.ui.icons.IconKind
import kotlin.math.roundToInt

/**
 * A large floating Liquid Glass card for the lower half of the screen: a round × button on
 * the left, the title centred in capitals, then the content.
 */
@Composable
fun GlassPanel(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .glass(RoundedCornerShape(Glass.PanelRadius), tint = 1.45f)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        CompositionLocalProvider(LocalBackdrop provides null) { Box(Modifier.fillMaxWidth().height(40.dp)) {
            GlassCircle(
                Modifier.size(38.dp).align(Alignment.CenterStart).testTag("panel_close").plainClickable(onClick = onClose),
            ) {
                GlassIcon(IconKind.CLOSE, Color.White, size = 18.dp)
            }
            Text(
                title,
                style = capsStyle(15.sp).copy(letterSpacing = 1.2.sp),
                modifier = Modifier.align(Alignment.Center),
            )
        } }
        Spacer(Modifier.height(10.dp))
        // Glass inside a panel is tinted only: the panel already frosts the scene.
        // Long panels scroll inside the card instead of running off the screen.
        CompositionLocalProvider(LocalBackdrop provides null) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(androidx.compose.foundation.rememberScrollState()),
                content = content,
            )
        }
    }
}

/**
 * A row of the FORMAT panel: small-caps label on the left, choices on the right. The active
 * choice is amber and preceded by a dot; unavailable ones are greyed out.
 */
@Composable
fun OptionRow(
    label: String,
    options: List<String>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (Int) -> Boolean = { true },
) {
    Row(
        modifier.fillMaxWidth().height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = capsStyle(11.sp, Glass.TextDim), modifier = Modifier.width(96.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { i, option ->
                val active = i == selected
                val on = enabled(i)
                val color = when {
                    active -> Glass.Accent
                    !on -> Glass.TextDisabled
                    else -> Color.White
                }
                Text(
                    (if (active) "• " else "") + option,
                    style = TextStyle(color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .testTag("option_${label}_$option")
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                        .plainClickable { onSelect(i) },
                )
            }
        }
    }
}

/** Small centred note at the bottom of a panel. */
@Composable
fun PanelNote(text: String) {
    Text(
        text,
        style = TextStyle(color = Glass.TextDim, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 16.sp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 8.dp, end = 8.dp),
    )
}

/**
 * Glass slider: thin grey track with an amber filled part and a round white handle.
 * [value] is 0..1.
 */
@Composable
fun GlassSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, testTag: String = "slider") {
    val current by rememberUpdatedState(value)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .testTag(testTag)
            .pointerInput(Unit) {
                detectTapGestures { onChange((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onChange((current + drag.x / size.width).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumb = 26.dp
        Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            val y = size.height / 2
            val x = size.width * value.coerceIn(0f, 1f)
            val w = 4.dp.toPx()
            drawLine(Color.White.copy(alpha = 0.28f), Offset(0f, y), Offset(size.width, y), w, StrokeCap.Round)
            drawLine(Glass.Accent, Offset(0f, y), Offset(x, y), w, StrokeCap.Round)
        }
        val maxX = maxWidth - thumb
        Box(
            Modifier
                .offset { IntOffset((maxX.toPx() * value.coerceIn(0f, 1f)).roundToInt(), 0) }
                .size(thumb)
                .shadow(4.dp, CircleShape)
                .background(Glass.Shutter, CircleShape)
                .border(1.dp, Color.White, CircleShape),
        )
    }
}

/** A small outlined pill button, filled when [active]. */
@Composable
fun PillButton(
    text: String,
    color: Color,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .border(1.3.dp, color.copy(alpha = if (active) 1f else 0.7f), RoundedCornerShape(50))
            .background(if (active) color.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .plainClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = capsStyle(11.sp, color))
    }
}
