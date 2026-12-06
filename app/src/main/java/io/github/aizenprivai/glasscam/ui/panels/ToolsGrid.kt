package io.github.aizenprivai.glasscam.ui.panels

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import io.github.aizenprivai.glasscam.ui.glass.LocalBackdrop
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.FlashMode
import io.github.aizenprivai.glasscam.model.Tool
import io.github.aizenprivai.glasscam.model.topItem
import io.github.aizenprivai.glasscam.ui.controls.Haptics
import io.github.aizenprivai.glasscam.ui.controls.capsStyle
import io.github.aizenprivai.glasscam.ui.controls.plainClickable
import io.github.aizenprivai.glasscam.ui.glass.Glass
import io.github.aizenprivai.glasscam.ui.glass.LensState
import io.github.aizenprivai.glasscam.ui.glass.LiquidLensHost
import io.github.aizenprivai.glasscam.ui.glass.glass
import io.github.aizenprivai.glasscam.ui.icons.GlassIcon
import io.github.aizenprivai.glasscam.ui.icons.IconKind
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val TileHeight = 92.dp

/**
 * The quick tools overlay: a 3 × 4 grid of glass tiles. Sliding a finger across the card moves a
 * luminous liquid lens with it and enlarges the tile under it; lifting the finger on a tile
 * activates it. In edit mode, tiles show whether they are pinned to the top bar.
 */
@Composable
fun ToolsGrid(
    state: CameraUiState,
    haptics: Haptics,
    onTool: (Tool) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tools = Tool.entries
    val scope = rememberCoroutineScope()
    val presence = remember { Animatable(0f) }
    val lensCenter = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var hovered by remember { mutableStateOf<Int?>(null) }
    val currentOnTool by rememberUpdatedState(onTool)
    val density = LocalDensity.current
    val lensSize = with(density) { 88.dp.toPx() }

    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .glass(RoundedCornerShape(Glass.PanelRadius + 4.dp), tint = 1.35f)
            .padding(horizontal = 10.dp, vertical = 18.dp)
            .testTag("tools_grid"),
    ) {
        CompositionLocalProvider(LocalBackdrop provides null) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(TileHeight * 4)) {
            val cellW = constraints.maxWidth / 3f
            val cellH = constraints.maxHeight / 4f
            fun hit(p: Offset): Int? {
                if (p.x < 0 || p.y < 0 || p.x >= cellW * 3 || p.y >= cellH * 4) return null
                return (p.y / cellH).toInt() * 3 + (p.x / cellW).toInt()
            }
            fun cellCenter(i: Int) = Offset(cellW * (i % 3 + 0.5f), cellH * (i / 3) + with(density) { 32.dp.toPx() })

            LiquidLensHost(
                lens = LensState(lensCenter.value, Size(lensSize, lensSize), presence.value),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TileHeight * 4)
                    .pointerInput(cellW, cellH) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            var pos = down.position
                            hovered = hit(pos)
                            scope.launch { lensCenter.snapTo(hovered?.let(::cellCenter) ?: pos) }
                            scope.launch { presence.animateTo(1f, Glass.lensSpring()) }
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                if (change.positionChange() != Offset.Zero) {
                                    change.consume()
                                    pos = change.position
                                    val h = hit(pos)
                                    if (h != hovered) {
                                        hovered = h
                                        if (h != null) haptics.segment()
                                    }
                                    // The lens follows the finger, pulled slightly toward the hovered tile.
                                    val target = h?.let { cellCenter(it) * 0.35f + pos * 0.65f } ?: pos
                                    scope.launch { lensCenter.animateTo(target, Glass.lensSpring()) }
                                }
                            }
                            val chosen = hit(pos)
                            hovered = null
                            scope.launch { presence.animateTo(0f, Glass.panelSpring()) }
                            if (chosen != null) {
                                haptics.segment()
                                currentOnTool(tools[chosen])
                            }
                        }
                    },
            ) {
                tools.forEachIndexed { i, tool ->
                    Tile(
                        tool = tool,
                        state = state,
                        hovered = hovered == i,
                        modifier = Modifier
                            .offset { IntOffset((cellW * (i % 3)).roundToInt(), (cellH * (i / 3)).roundToInt()) }
                            .width(with(density) { cellW.toDp() })
                            .height(TileHeight)
                            .testTag("tool_${tool.name}"),
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun Tile(tool: Tool, state: CameraUiState, hovered: Boolean, modifier: Modifier) {
    val active = state.isActive(tool)
    val scale by animateFloatAsState(if (hovered) 1.15f else 1f, Glass.lensSpring(), label = "tileScale")
    val iconColor by animateColorAsState(if (active) Glass.Accent else Color.White, label = "tileColor")
    Column(
        modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(60.dp).glass(CircleShape, tint = 0.9f, accent = if (active) Glass.Accent else null),
                contentAlignment = Alignment.Center,
            ) {
                GlassIcon(iconFor(tool, state), iconColor, size = 26.dp)
            }
            if (state.editingShortcuts) {
                val item = tool.topItem()
                if (item != null) {
                    val pinned = item in state.photoShortcuts
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 4.dp, y = (-2).dp)
                            .size(20.dp)
                            .background(if (pinned) Glass.Accent else Color.White.copy(alpha = 0.85f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlassIcon(if (pinned) IconKind.CHECK else IconKind.PLUS, Color.Black, size = 14.dp)
                    }
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(tool.label, style = capsStyle(10.sp, if (active) Glass.Accent else Color.White.copy(alpha = 0.9f)))
    }
}

private fun iconFor(tool: Tool, s: CameraUiState): IconKind = when (tool) {
    Tool.FLASH -> when (s.flash) {
        FlashMode.OFF -> IconKind.FLASH_OFF
        FlashMode.AUTO -> IconKind.FLASH_AUTO
        FlashMode.ON -> IconKind.FLASH_ON
    }
    Tool.LIVE -> IconKind.LIVE
    Tool.ASPECT -> IconKind.ASPECT
    Tool.HDR -> IconKind.HDR
    Tool.EXPOSURE -> IconKind.EXPOSURE
    Tool.GUIDES -> IconKind.GUIDES
    Tool.TIMER -> IconKind.TIMER
    Tool.FILTER -> IconKind.FILTERS
    Tool.GLASS -> IconKind.GLASS
    Tool.TOOLS -> IconKind.WRENCH
    Tool.WATERMARK -> IconKind.WATERMARK
    Tool.ABOUT -> IconKind.INFO
}

/** The "Edit" pill shown at the top left while the tools grid is open. */
@Composable
fun EditPill(editing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .glass(RoundedCornerShape(50), accent = if (editing) Glass.Accent else null)
            .plainClickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp)
            .testTag("edit_pill"),
    ) {
        Text(
            if (editing) "Done" else "Edit",
            style = TextStyle(color = if (editing) Glass.Accent else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}
