package io.github.aizenprivai.glasscam.ui.panels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aizenprivai.glasscam.model.ApertureMath
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.ui.glass.Glass
import io.github.aizenprivai.glasscam.ui.glass.glass
import androidx.compose.ui.graphics.Color

/**
 * Bokeh control of portrait and cinematic modes: simulated aperture, the AI depth toggle
 * (Depth Anything v2), the depth-map view, and the blur slider.
 */
@Composable
fun DepthControl(
    state: CameraUiState,
    onAperture: (Float) -> Unit,
    onAi: () -> Unit,
    onDepthMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .glass(RoundedCornerShape(26.dp), tint = 1.1f)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("depth_control"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                ApertureMath.label(state.aperture),
                style = TextStyle(color = Glass.Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
            )
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(
                    state.depthAccelerator?.let { "AI • DA2 · $it" } ?: "AI • DA2",
                    if (state.depthAvailable) Glass.Accent else Glass.TextDisabled,
                    active = state.aiDepth && state.depthAvailable,
                    onClick = onAi,
                    modifier = Modifier.testTag("ai_depth"),
                )
                PillButton("DEPTH", Color.White, active = state.showDepthMap, onClick = onDepthMap, modifier = Modifier.testTag("depth_map"))
            }
        }
        GlassSlider(
            value = ApertureMath.toSlider(state.aperture),
            onChange = { onAperture(ApertureMath.fromSlider(it)) },
            testTag = "aperture_slider",
        )
    }
}
