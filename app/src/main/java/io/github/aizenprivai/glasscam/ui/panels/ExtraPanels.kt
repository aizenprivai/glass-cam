package io.github.aizenprivai.glasscam.ui.panels

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aizenprivai.glasscam.CameraActions
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.Filter
import io.github.aizenprivai.glasscam.model.ProSettings
import io.github.aizenprivai.glasscam.ui.controls.capsStyle
import io.github.aizenprivai.glasscam.ui.controls.plainClickable
import io.github.aizenprivai.glasscam.ui.glass.Glass
import io.github.aizenprivai.glasscam.ui.glass.glass
import java.util.Locale
import kotlin.math.roundToInt

/** Exposure compensation, −2 … +2 EV. */
@Composable
fun ExposurePanel(state: CameraUiState, actions: CameraActions, modifier: Modifier = Modifier) {
    GlassPanel("EXPOSURE", actions::closePanel, modifier.testTag("exposure_panel")) {
        val ev = state.exposureEv
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (ev > 0) "+" else "") + String.format(Locale.US, "%.1f EV", ev),
                style = TextStyle(color = Glass.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f),
            )
            PillButton("RESET", Color.White, active = false, onClick = { actions.setExposure(0f) })
        }
        GlassSlider(
            value = (ev + 2f) / 4f,
            onChange = { actions.setExposure(((it * 4f - 2f) * 3).roundToInt() / 3f) },
            testTag = "exposure_slider",
        )
    }
}

/** Colour filters as a row of chips. */
@Composable
fun FiltersPanel(state: CameraUiState, actions: CameraActions, modifier: Modifier = Modifier) {
    GlassPanel("FILTER", actions::closePanel, modifier.testTag("filters_panel")) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Filter.entries.forEach { f ->
                PillButton(
                    f.label.uppercase(),
                    if (f == state.filter) Glass.Accent else Color.White,
                    active = f == state.filter,
                    onClick = { actions.setFilter(f) },
                )
            }
        }
        PanelNote("Filters apply to the viewfinder, photos and videos.")
    }
}

/** Appearance of the Liquid Glass material. */
@Composable
fun GlassSettingsPanel(state: CameraUiState, actions: CameraActions, modifier: Modifier = Modifier) {
    GlassPanel("GLASS", actions::closePanel, modifier.testTag("glass_panel")) {
        val g = state.glass
        LabeledSlider("FROST", g.blur) { actions.setGlass(g.copy(blur = it)) }
        LabeledSlider("TINT", g.tint / 0.9f) { actions.setGlass(g.copy(tint = it * 0.9f)) }
        OptionRow("LIQUID LENS", listOf("Off", "On"), if (g.lens) 1 else 0, { actions.setGlass(g.copy(lens = it == 1)) })
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = capsStyle(11.sp, Glass.TextDim), modifier = Modifier.padding(end = 12.dp).fillMaxWidth(0.28f))
        GlassSlider(value, onChange, testTag = "slider_$label")
    }
}

/** General settings (TOOLS tile). */
@Composable
fun SettingsPanel(state: CameraUiState, actions: CameraActions, modifier: Modifier = Modifier) {
    GlassPanel("TOOLS", actions::closePanel, modifier.testTag("settings_panel")) {
        OptionRow("HAPTICS", listOf("Off", "On"), if (state.haptics) 1 else 0, { actions.setHaptics(it == 1) })
        OptionRow("MIRROR SELFIE", listOf("Off", "On"), if (state.mirrorFront) 1 else 0, { actions.setMirrorFront(it == 1) })
        OptionRow("GUIDES", listOf("Off", "On"), if (state.guides) 1 else 0, { actions.tool(io.github.aizenprivai.glasscam.model.Tool.GUIDES) })
        OptionRow("LEVEL", listOf("Off", "On"), if (state.level) 1 else 0, { actions.setLevel(it == 1) })
        OptionRow("VOLUME KEYS", listOf("Off", "Shutter"), if (state.volumeShutter) 1 else 0, { actions.setVolumeShutter(it == 1) })
        OptionRow("ZEBRA", listOf("Off", "On"), if (state.zebra) 1 else 0, { actions.setZebra(it == 1) })
        OptionRow("PEAKING", listOf("Off", "On"), if (state.peaking) 1 else 0, { actions.setPeaking(it == 1) })
        PanelNote("The level shows with the guides. Zebra stripes mark clipped highlights; peaking outlines what is in focus. Photos and videos are saved to DCIM/GlassCam.")
    }
}

/** About Glass Cam and its open-source parts. */
@Composable
fun AboutPanel(actions: CameraActions, version: String, modifier: Modifier = Modifier) {
    GlassPanel("ABOUT", actions::closePanel, modifier.testTag("about_panel")) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Glass Cam", style = TextStyle(color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold))
            Text("Version $version", style = TextStyle(color = Glass.TextDim, fontSize = 13.sp))
            Text(
                "A camera with a Liquid Glass interface.\n" +
                    "Portrait depth: Depth Anything V2 Small (Apache-2.0), run on-device with LiteRT.\n" +
                    "Camera: Android CameraX. Everything stays on your phone.",
                style = TextStyle(color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

/** PRO mode: manual ISO, shutter speed, white balance and focus; tap a value to cycle it. */
@Composable
fun ProControls(state: CameraUiState, actions: CameraActions, modifier: Modifier = Modifier) {
    val pro = state.pro
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .glass(RoundedCornerShape(24.dp), tint = 1.1f)
            .padding(vertical = 10.dp)
            .testTag("pro_controls"),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        ProValue("ISO", pro.iso?.toString() ?: "AUTO") {
            actions.setPro(pro.copy(iso = cycle(ISO_VALUES, pro.iso)))
        }
        ProValue("S", pro.shutterNs?.let { shutterLabel(it) } ?: "AUTO") {
            actions.setPro(pro.copy(shutterNs = cycle(SHUTTER_VALUES, pro.shutterNs)))
        }
        ProValue("WB", pro.whiteBalanceK?.let { "${it}K" } ?: "AUTO") {
            actions.setPro(pro.copy(whiteBalanceK = cycle(WB_VALUES, pro.whiteBalanceK)))
        }
        ProValue("MF", pro.focus?.let { if (it == 0f) "∞" else String.format(Locale.US, "%.1f", it) } ?: "AUTO") {
            actions.setPro(pro.copy(focus = cycle(FOCUS_VALUES, pro.focus)))
        }
        ProValue("", "RESET") { actions.setPro(ProSettings()) }
    }
}

@Composable
private fun ProValue(label: String, value: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.plainClickable(onClick = onClick).padding(4.dp)) {
        Text(label, style = capsStyle(9.sp, Glass.TextDim))
        Text(value, style = TextStyle(color = if (value == "AUTO") Color.White else Glass.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold))
    }
}

/** Next value after [current] in [values], wrapping back to automatic (null). */
fun <T> cycle(values: List<T>, current: T?): T? {
    if (current == null) return values.first()
    val i = values.indexOf(current)
    return if (i < 0 || i == values.lastIndex) null else values[i + 1]
}

fun shutterLabel(ns: Long): String {
    val seconds = ns / 1e9
    return if (seconds >= 0.3) String.format(Locale.US, "%.1fs", seconds) else "1/${(1 / seconds).roundToInt()}"
}

private val ISO_VALUES = listOf(50, 100, 200, 400, 800, 1600, 3200)
private val SHUTTER_VALUES = listOf(1_000_000L, 2_000_000L, 4_000_000L, 8_333_333L, 16_666_666L, 33_333_333L, 125_000_000L, 500_000_000L)
private val WB_VALUES = listOf(3000, 4000, 5500, 6500, 7500)
private val FOCUS_VALUES = listOf(0f, 0.2f, 0.5f, 1f, 2f, 5f)
