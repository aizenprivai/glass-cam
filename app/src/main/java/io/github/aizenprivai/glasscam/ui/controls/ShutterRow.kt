package io.github.aizenprivai.glasscam.ui.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import io.github.aizenprivai.glasscam.ui.glass.glass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.CaptureMode
import io.github.aizenprivai.glasscam.ui.glass.Glass
import io.github.aizenprivai.glasscam.ui.glass.GlassCircle
import io.github.aizenprivai.glasscam.ui.icons.GlassIcon
import io.github.aizenprivai.glasscam.ui.icons.IconKind

/** The shutter, centred, with the tools grid button on its right. */
@Composable
fun ShutterRow(
    state: CameraUiState,
    onShutter: () -> Unit,
    onGrid: () -> Unit,
    gridOpen: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().height(96.dp)) {
        Shutter(state, onShutter, Modifier.align(Alignment.Center))
        GlassCircle(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 30.dp)
                .size(Glass.ControlSize)
                .testTag("grid_button")
                .plainClickable(onClick = onGrid),
            accent = if (gridOpen) Glass.Accent else null,
        ) {
            GlassIcon(IconKind.DOTS, if (gridOpen) Glass.Accent else Color.White, size = 20.dp)
        }
    }
}

/**
 * Circular shutter in a thin ring: off-white for photo modes, red for video. While recording the
 * red disc shrinks into a rounded square.
 */
@Composable
fun Shutter(state: CameraUiState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, Glass.lensSpring(), label = "shutterScale")
    val video = state.mode.isVideo
    val color by animateColorAsState(if (video) Glass.Record else Glass.Shutter, label = "shutterColor")
    val innerSize by animateDpAsState(if (state.recording) 30.dp else 64.dp, Glass.panelSpring(), label = "inner")
    val corner by animateDpAsState(if (state.recording) 8.dp else 32.dp, Glass.panelSpring(), label = "corner")
    Box(
        modifier
            .size(94.dp)
            .testTag("shutter")
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .glass(CircleShape, tint = 0.7f)
            .clickable(interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(80.dp)) {
            drawCircle(Color.White.copy(alpha = 0.92f), radius = size.minDimension / 2 - 2.dp.toPx(), style = Stroke(3.2.dp.toPx()))
        }
        Box(Modifier.size(innerSize).clip(RoundedCornerShape(corner)).background(color))
    }
}

/** Gallery thumbnail, mode carousel and camera switch along the bottom edge. */
@Composable
fun BottomBar(
    state: CameraUiState,
    thumbnail: ImageBitmap?,
    haptics: Haptics,
    onSelectMode: (CaptureMode) -> Unit,
    onGallery: () -> Unit,
    onSwitch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var spin by remember { mutableFloatStateOf(0f) }
    val rotation by animateFloatAsState(spin, Glass.panelSpring(), label = "switchSpin")
    Row(
        modifier.fillMaxWidth().padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(Glass.ControlSize)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                .testTag("gallery")
                .plainClickable(onClick = onGallery),
        ) {
            if (thumbnail != null) {
                Image(thumbnail, "Last capture", Modifier.size(Glass.ControlSize), contentScale = ContentScale.Crop)
            }
        }
        ModeCarousel(state.mode, onSelectMode, haptics, Modifier.weight(1f).padding(horizontal = 12.dp))
        GlassCircle(
            Modifier
                .size(Glass.ControlSize)
                .testTag("switch_camera")
                .plainClickable {
                    spin += 180f
                    haptics.segment()
                    onSwitch()
                },
        ) {
            GlassIcon(IconKind.SWITCH, Color.White, Modifier.graphicsLayer { rotationZ = rotation }, size = 22.dp)
        }
    }
}

