package io.github.aizenprivai.glasscam.ui.controls

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Haptic feedback for the camera's controls; does nothing when the user turned it off. */
class Haptics(private val view: View, private val enabled: Boolean) {
    /** A zoom wheel graduation passing under the marker. */
    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)

    /** Mode change, tile activation. */
    fun segment() = perform(
        if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK,
    )

    /** Shutter, panel open. */
    fun confirm() = perform(HapticFeedbackConstants.CONFIRM)

    private fun perform(type: Int) {
        if (enabled) view.performHapticFeedback(type)
    }
}

@Composable
fun rememberHaptics(enabled: Boolean): Haptics {
    val view = LocalView.current
    return remember(view, enabled) { Haptics(view, enabled) }
}

/** Clickable without the Material ripple: glass controls give their own feedback. */
fun Modifier.plainClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(interactionSource = MutableInteractionSource(), indication = null, enabled = enabled, onClick = onClick))

/** Small caps label style used across panels. */
fun capsStyle(size: TextUnit = 11.sp, color: Color = Color.White) = TextStyle(
    color = color,
    fontSize = size,
    fontWeight = FontWeight.Bold,
    letterSpacing = 0.8.sp,
)

/** Text in a thin rounded outline, like the LUT and LOG badges. */
@Composable
fun OutlinedBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .border(1.3.dp, color, RoundedCornerShape(5.dp))
            .padding(horizontal = 4.dp, vertical = 1.5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = capsStyle(9.sp, color).copy(letterSpacing = 0.3.sp))
    }
}

/** Text inside four corner brackets, like the ratio and video format badges. */
@Composable
fun BracketBadge(modifier: Modifier = Modifier, color: Color, content: @Composable BoxScope.() -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val l = size.minDimension * 0.28f
            val w = 1.5.dp.toPx()
            val r = size.width
            val b = size.height
            fun seg(a: Offset, c: Offset) = drawLine(color, a, c, strokeWidth = w, cap = StrokeCap.Round)
            seg(Offset(0f, l), Offset(0f, 0f)); seg(Offset(0f, 0f), Offset(l, 0f))
            seg(Offset(r - l, 0f), Offset(r, 0f)); seg(Offset(r, 0f), Offset(r, l))
            seg(Offset(0f, b - l), Offset(0f, b)); seg(Offset(0f, b), Offset(l, b))
            seg(Offset(r - l, b), Offset(r, b)); seg(Offset(r, b), Offset(r, b - l))
        }
        content()
    }
}
