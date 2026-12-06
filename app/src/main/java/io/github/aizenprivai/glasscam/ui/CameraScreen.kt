package io.github.aizenprivai.glasscam.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import io.github.aizenprivai.glasscam.CameraActions
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.CaptureMode
import io.github.aizenprivai.glasscam.model.Panel
import io.github.aizenprivai.glasscam.ui.controls.BottomBar
import io.github.aizenprivai.glasscam.ui.controls.ShutterRow
import io.github.aizenprivai.glasscam.ui.controls.TopBar
import io.github.aizenprivai.glasscam.ui.controls.ZoomPresets
import io.github.aizenprivai.glasscam.ui.controls.ZoomWheel
import io.github.aizenprivai.glasscam.ui.controls.plainClickable
import io.github.aizenprivai.glasscam.ui.controls.rememberHaptics
import io.github.aizenprivai.glasscam.ui.glass.Glass
import io.github.aizenprivai.glasscam.ui.glass.LocalBackdrop
import io.github.aizenprivai.glasscam.ui.glass.LocalGlassSettings
import io.github.aizenprivai.glasscam.ui.glass.backdropSource
import io.github.aizenprivai.glasscam.ui.glass.glass
import io.github.aizenprivai.glasscam.ui.glass.rememberBackdrop
import io.github.aizenprivai.glasscam.ui.panels.AboutPanel
import io.github.aizenprivai.glasscam.ui.panels.DepthControl
import io.github.aizenprivai.glasscam.ui.panels.EditPill
import io.github.aizenprivai.glasscam.ui.panels.ExposurePanel
import io.github.aizenprivai.glasscam.ui.panels.FiltersPanel
import io.github.aizenprivai.glasscam.ui.panels.FormatPanel
import io.github.aizenprivai.glasscam.ui.panels.GlassSettingsPanel
import io.github.aizenprivai.glasscam.ui.panels.ProControls
import io.github.aizenprivai.glasscam.ui.panels.SettingsPanel
import io.github.aizenprivai.glasscam.ui.panels.ToolsGrid
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The whole camera screen. [preview] draws the camera feed (or a stand-in in tests); every
 * control floats over it. Pure UI: all decisions go through [actions].
 */
@Composable
fun CameraScreen(
    state: CameraUiState,
    thumbnail: ImageBitmap?,
    actions: CameraActions,
    version: String,
    modifier: Modifier = Modifier,
    useBackdrop: Boolean = true,
    preview: @Composable (Modifier) -> Unit,
) {
    // Level 1: the camera feed, sampled by the controls floating on it.
    // Level 2: feed + controls, sampled by the panels opened over them.
    val backdrop = if (useBackdrop) rememberBackdrop() else null
    val sceneBackdrop = if (useBackdrop) rememberBackdrop() else null
    val density = LocalDensity.current
    backdrop?.blurRadius = with(density) { (30.dp * state.glass.blur).toPx() }
    sceneBackdrop?.blurRadius = with(density) { (34.dp * state.glass.blur).toPx() }
    val haptics = rememberHaptics(state.haptics)
    val scope = rememberCoroutineScope()

    CompositionLocalProvider(LocalBackdrop provides backdrop, LocalGlassSettings provides state.glass) {
        BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val frameTop = top + 4.dp
            val bottomBarBottom = bottom + 10.dp
            val shutterBottom = bottomBarBottom + Glass.ControlSize + 12.dp
            val maxFrame = maxHeight - frameTop - bottomBarBottom - Glass.ControlSize - 10.dp
            // 9:16 fills the screen down to the mode bar, like the reference; other ratios are exact.
            val frameHeight by animateDpAsState(
                if (state.aspect == io.github.aizenprivai.glasscam.model.AspectRatio.NINE_SIXTEEN) {
                    maxFrame
                } else {
                    min(maxWidth / state.aspect.ratio, maxFrame)
                },
                Glass.panelSpring(),
                label = "frameHeight",
            )
            val switchBlur by animateDpAsState(if (state.switching) 26.dp else 0.dp, tween(260), label = "switchBlur")
            val toolsOpen = state.panel == Panel.TOOLS
          Box(
            Modifier
                .fillMaxSize()
                .let { if (sceneBackdrop != null) it.backdropSource(sceneBackdrop) else it }
                .background(Color.Black),
          ) {

            // ---- Viewfinder ----
            var focus by remember { mutableStateOf<Offset?>(null) }
            var focusKey by remember { mutableIntStateOf(0) }
            Box(
                Modifier
                    .padding(top = frameTop)
                    .fillMaxWidth()
                    .height(frameHeight)
                    .clip(RoundedCornerShape(Glass.ViewfinderRadius))
                    .testTag("viewfinder")
                    .pointerInput(Unit) {
                        detectTapGestures { p ->
                            focus = p
                            focusKey++
                            actions.focusAt(p.x / size.width, p.y / size.height)
                        }
                    },
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .let { if (backdrop != null) it.backdropSource(backdrop) else it }
                        .blur(switchBlur),
                ) {
                    preview(Modifier.fillMaxSize())
                }
                if (state.guides) GuidesOverlay()
                if (state.guides && state.level) {
                    io.github.aizenprivai.glasscam.ui.controls.LevelIndicator(haptics, Modifier.fillMaxSize())
                }
                focus?.let { FocusRing(it, focusKey) }
                state.countdown?.let { n ->
                    Text(
                        "$n",
                        style = TextStyle(color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Light),
                        modifier = Modifier.align(Alignment.Center).testTag("countdown"),
                    )
                }
            }

            // ---- Top bar ----
            AnimatedVisibility(
                !toolsOpen,
                Modifier.padding(top = frameTop),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TopBar(state, actions::topItem)
                    if (state.recording) RecordingPill(state.recordingSeconds)
                }
            }

            // ---- Zoom wheel (under the shutter, over the viewfinder) ----
            val wheelHeight = 210.dp
            AnimatedVisibility(
                state.zoomWheelOpen && state.panel == Panel.NONE,
                Modifier.align(Alignment.BottomCenter).padding(bottom = shutterBottom),
                enter = fadeIn(Glass.panelSpring()) + scaleIn(Glass.panelSpring(), initialScale = 0.85f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)),
                exit = fadeOut(Glass.panelSpring()) + scaleOut(Glass.panelSpring(), targetScale = 0.9f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)),
            ) {
                var interactions by remember { mutableIntStateOf(0) }
                LaunchedEffect(interactions) {
                    delay(1800)
                    actions.setZoomWheel(false)
                }
                ZoomWheel(
                    state,
                    haptics,
                    onZoom = actions::setZoom,
                    onInteract = { interactions++ },
                    height = wheelHeight,
                )
            }

            // ---- Controls above the shutter ----
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = shutterBottom + 96.dp + 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(!state.zoomWheelOpen, enter = fadeIn(), exit = fadeOut()) {
                    ZoomPresets(
                        state,
                        onPreset = { target ->
                            haptics.segment()
                            scope.launch {
                                animate(state.zoom, target, animationSpec = Glass.panelSpring()) { v, _ -> actions.setZoom(v) }
                            }
                        },
                        onOpenWheel = {
                            haptics.confirm()
                            actions.setZoomWheel(true)
                        },
                        onDrag = { dx ->
                            actions.setZoom(
                                io.github.aizenprivai.glasscam.model.ZoomMath.dragZoom(state.zoom, dx, 260f, state.minZoom, state.maxZoom),
                            )
                        },
                        onDragEnd = {},
                    )
                }
                Spacer(Modifier.height(6.dp))
                AnimatedVisibility(
                    state.mode.hasDepth && !state.zoomWheelOpen,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                ) {
                    DepthControl(state, actions::setAperture, actions::toggleAiDepth, actions::toggleDepthMap)
                }
                AnimatedVisibility(
                    state.mode == CaptureMode.PRO && !state.zoomWheelOpen,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                ) {
                    ProControls(state, actions)
                }
            }

            ShutterRow(
                state,
                onShutter = {
                    haptics.confirm()
                    actions.shutter()
                },
                onGrid = {
                    haptics.segment()
                    if (toolsOpen) actions.closePanel() else actions.openPanel(Panel.TOOLS)
                },
                gridOpen = toolsOpen,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = shutterBottom),
            )

            BottomBar(
                state,
                thumbnail,
                haptics,
                onSelectMode = actions::selectMode,
                onGallery = actions::openGallery,
                onSwitch = actions::switchLens,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarBottom),
            )

          }

          // ---- Panels: frosted over the whole scene ----
          CompositionLocalProvider(LocalBackdrop provides sceneBackdrop) {
            val panelOpen = state.panel != Panel.NONE
            if (panelOpen) {
                Box(Modifier.fillMaxSize().testTag("scrim").plainClickable { actions.closePanel() })
            }
            PanelHost(state, actions, version, haptics, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarBottom))

            AnimatedVisibility(
                toolsOpen,
                Modifier.padding(top = frameTop + 12.dp, start = 16.dp),
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
            ) {
                EditPill(state.editingShortcuts, actions::toggleEditShortcuts)
            }

            Toast(state.message, actions::dismissMessage, Modifier.align(Alignment.TopCenter).padding(top = frameTop + 70.dp))
          }
        }
    }
}

@Composable
private fun PanelHost(
    state: CameraUiState,
    actions: CameraActions,
    version: String,
    haptics: io.github.aizenprivai.glasscam.ui.controls.Haptics,
    modifier: Modifier,
) {
    val enter = slideInVertically(Glass.panelSpring()) { it / 3 } + fadeIn(Glass.panelSpring()) +
        scaleIn(Glass.panelSpring(), initialScale = 0.92f)
    val exit = slideOutVertically(Glass.panelSpring()) { it / 3 } + fadeOut(Glass.panelSpring()) +
        scaleOut(Glass.panelSpring(), targetScale = 0.95f)
    Box(modifier) {
        for (panel in Panel.entries) {
            if (panel == Panel.NONE) continue
            AnimatedVisibility(state.panel == panel, enter = enter, exit = exit) {
                // Panels swallow taps so they don't reach the scrim.
                Box(Modifier.pointerInput(Unit) { detectTapGestures { } }) {
                    when (panel) {
                        Panel.FORMAT -> FormatPanel(state, actions)
                        Panel.TOOLS -> ToolsGrid(state, haptics, actions::tool)
                        Panel.EXPOSURE -> ExposurePanel(state, actions)
                        Panel.FILTERS -> FiltersPanel(state, actions)
                        Panel.GLASS -> GlassSettingsPanel(state, actions)
                        Panel.SETTINGS -> SettingsPanel(state, actions)
                        Panel.ABOUT -> AboutPanel(actions, version)
                        Panel.NONE -> Unit
                    }
                }
            }
        }
    }
}

/** Rule-of-thirds grid. */
@Composable
private fun GuidesOverlay() {
    Canvas(Modifier.fillMaxSize()) {
        val c = Color.White.copy(alpha = 0.35f)
        for (i in 1..2) {
            drawLine(c, Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1.dp.toPx())
            drawLine(c, Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1.dp.toPx())
        }
    }
}

/** Amber focus square that shrinks in place and fades out. */
@Composable
private fun FocusRing(at: Offset, key: Int) {
    val scale = remember(key) { Animatable(1.4f) }
    val alpha = remember(key) { Animatable(1f) }
    LaunchedEffect(key) {
        launch { scale.animateTo(1f, Glass.lensSpring()) }
        delay(1100)
        alpha.animateTo(0f, tween(300))
    }
    val size: Dp = 72.dp
    val px = with(LocalDensity.current) { size.toPx() }
    Canvas(
        Modifier
            .offset { IntOffset((at.x - px / 2).toInt(), (at.y - px / 2).toInt()) }
            .size(size)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            },
    ) {
        drawRoundRect(
            Glass.Accent,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
            style = Stroke(1.5.dp.toPx()),
        )
    }
}

@Composable
private fun RecordingPill(seconds: Int) {
    Row(
        Modifier
            .glass(RoundedCornerShape(50), tint = 1.2f)
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .testTag("recording_timer"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).background(Glass.Record, CircleShape))
        Text(
            "%02d:%02d".format(seconds / 60, seconds % 60),
            style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
private fun Toast(message: String?, onDismiss: () -> Unit, modifier: Modifier) {
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) {
        if (message != null) {
            shown = message
            delay(2200)
            onDismiss()
        }
    }
    val visible = message != null
    val alpha by animateFloatAsState(if (visible) 1f else 0f, label = "toast")
    if (alpha > 0.01f && shown != null) {
        Box(
            modifier
                .graphicsLayer { this.alpha = alpha }
                .glass(RoundedCornerShape(50), tint = 1.4f)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(shown ?: "", style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium))
        }
    }
}
