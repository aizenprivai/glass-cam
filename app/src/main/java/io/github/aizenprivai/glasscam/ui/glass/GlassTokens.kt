package io.github.aizenprivai.glasscam.ui.glass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Colours, sizes and motion of the Liquid Glass design. */
object Glass {
    /** Accent for active states: golden amber. */
    val Accent = Color(0xFFFFD60A)

    /** Video shutter and recording dot. */
    val Record = Color(0xFFFF3B30)

    /** Off-white of the photo shutter. */
    val Shutter = Color(0xFFF4EFE6)

    val Text = Color.White
    val TextDim = Color.White.copy(alpha = 0.62f)
    val TextDisabled = Color.White.copy(alpha = 0.32f)

    /** Base tint of dark glass; multiplied by the user's tint setting. */
    val Tint = Color(0xFF16161A)

    val ViewfinderRadius = 30.dp
    val PanelRadius = 34.dp
    val ControlSize = 50.dp

    /** Spring used for panels, the wheel and the lens. */
    fun <T> panelSpring() = spring<T>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)

    fun <T> lensSpring() = spring<T>(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
}
