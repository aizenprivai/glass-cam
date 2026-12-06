package io.github.aizenprivai.glasscam.ui.panels

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.github.aizenprivai.glasscam.CameraActions
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.FrameRate
import io.github.aizenprivai.glasscam.model.VideoResolution

/** Video format settings: resolution, frame rate, HDR, LUT and fake log. */
@Composable
fun FormatPanel(state: CameraUiState, actions: CameraActions, modifier: Modifier = Modifier) {
    GlassPanel("FORMAT", onClose = actions::closePanel, modifier = modifier.testTag("format_panel")) {
        val resolutions = VideoResolution.entries
        OptionRow(
            "RESOLUTION",
            resolutions.map { it.label },
            resolutions.indexOf(state.resolution),
            onSelect = { actions.setResolution(resolutions[it]) },
            enabled = { resolutions[it] in state.supportedResolutions },
        )
        val rates = FrameRate.entries
        OptionRow(
            "FPS",
            rates.map { "${it.fps}" },
            rates.indexOf(state.frameRate),
            onSelect = { actions.setFrameRate(rates[it]) },
            enabled = { rates[it] in state.supportedFrameRates },
        )
        OptionRow(
            "HDR VIDEO",
            listOf("Off", "HLG 10-bit"),
            selected = if (state.hdrVideo && state.hdrVideoAvailable) 1 else 0,
            onSelect = { actions.setHdrVideo(it == 1) },
            enabled = { it == 0 || state.hdrVideoAvailable },
        )
        val lutOptions = buildList {
            add("Off")
            state.lutName?.let { add(it.take(12)) }
            add("+ Add LUT")
        }
        OptionRow(
            "LUT",
            lutOptions,
            selected = if (state.lutEnabled && state.lutName != null) 1 else 0,
            onSelect = { i ->
                when {
                    i == 0 -> actions.setLutEnabled(false)
                    i == lutOptions.lastIndex -> actions.addLut()
                    else -> actions.setLutEnabled(true)
                }
            },
        )
        OptionRow(
            "FAKE LOG",
            listOf("Off", "On"),
            selected = if (state.fakeLog) 1 else 0,
            onSelect = { actions.setFakeLog(it == 1) },
        )
        PanelNote(
            "Records flat Apple-Log-style footage. Turn on a LUT (e.g. Apple Log 2 Restore) to restore the look.",
        )
    }
}
