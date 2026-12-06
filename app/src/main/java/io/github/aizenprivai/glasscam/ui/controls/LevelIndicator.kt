package io.github.aizenprivai.glasscam.ui.controls

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.aizenprivai.glasscam.ui.glass.Glass
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

/** Tilt maths for the level, kept apart from Android so it can be unit-tested. */
object LevelMath {
    /**
     * Roll of the phone in degrees from gravity along its x and y axes: 0 upright in portrait,
     * ±90 in landscape. Positive when the top of the phone leans to the right.
     */
    fun roll(gx: Float, gy: Float): Float = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()

    /** Signed angle to the nearest square orientation (0, ±90, 180): what the level shows. */
    fun deviation(roll: Float): Float {
        val nearest = (roll / 90f).roundToInt() * 90f
        return roll - nearest
    }

    /** The phone lies flat (screen up or down): roll means nothing then. */
    fun isFlat(gz: Float): Boolean = abs(gz) > 8.6f

    /** Within this many degrees the horizon counts as level. */
    const val LEVEL_TOLERANCE = 1f
}

/**
 * The horizon level: two fixed marks and a line between them that tilts with the phone. When
 * the picture is level the line joins the marks, turns amber and gives one haptic tick.
 * Hidden while the phone lies flat.
 */
@Composable
fun LevelIndicator(haptics: Haptics, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var deviation by remember { mutableFloatStateOf(0f) }
    var flat by remember { mutableStateOf(true) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var smooth = Float.NaN
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (gx, gy, gz) = event.values
                flat = LevelMath.isFlat(gz)
                val d = LevelMath.deviation(LevelMath.roll(gx, gy))
                // Light low-pass so the line doesn't shimmer; restart on jumps between orientations.
                smooth = if (smooth.isNaN() || abs(d - smooth) > 20f) d else smooth + (d - smooth) * 0.25f
                deviation = smooth
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager.unregisterListener(listener) }
    }
    val level = !flat && abs(deviation) < LevelMath.LEVEL_TOLERANCE
    LaunchedEffect(level) { if (level) haptics.tick() }
    val color by animateColorAsState(if (level) Glass.Accent else Color.White.copy(alpha = 0.85f), label = "levelColor")
    if (flat) return
    Canvas(modifier.testTag("level")) {
        val c = center
        val half = 70.dp.toPx()
        val gap = 10.dp.toPx()
        val mark = 22.dp.toPx()
        val stroke = 1.6.dp.toPx()
        // Fixed reference marks on both sides.
        drawLine(color, Offset(c.x - half - gap - mark, c.y), Offset(c.x - half - gap, c.y), stroke, StrokeCap.Round)
        drawLine(color, Offset(c.x + half + gap, c.y), Offset(c.x + half + gap + mark, c.y), stroke, StrokeCap.Round)
        // The tilting line: it stays horizontal in the world, so it turns against the phone.
        rotate(-deviation, c) {
            drawLine(color, Offset(c.x - half, c.y), Offset(c.x + half, c.y), stroke * if (level) 1.6f else 1f, StrokeCap.Round)
        }
    }
}
