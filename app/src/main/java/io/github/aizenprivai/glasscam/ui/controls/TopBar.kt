package io.github.aizenprivai.glasscam.ui.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.CaptureMode
import io.github.aizenprivai.glasscam.model.Filter
import io.github.aizenprivai.glasscam.model.FlashMode
import io.github.aizenprivai.glasscam.model.TimerSetting
import io.github.aizenprivai.glasscam.model.TopItem
import io.github.aizenprivai.glasscam.model.topBarItems
import io.github.aizenprivai.glasscam.ui.glass.Glass
import io.github.aizenprivai.glasscam.ui.icons.GlassIcon
import io.github.aizenprivai.glasscam.ui.icons.IconKind

/**
 * The floating top bar: six controls whose set depends on the mode (see [topBarItems]).
 * Active controls are amber; unavailable ones are greyed out.
 */
@Composable
fun TopBar(state: CameraUiState, onItem: (TopItem) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        topBarItems(state).forEach { item ->
            Box(
                Modifier.size(44.dp).testTag("top_${item.name}").plainClickable { onItem(item) },
                contentAlignment = Alignment.Center,
            ) {
                TopBarItem(item, state)
            }
        }
    }
}

@Composable
private fun TopBarItem(item: TopItem, s: CameraUiState) {
    val active = isActive(item, s)
    val enabled = isEnabled(item, s)
    val target = when {
        !enabled -> Glass.TextDisabled
        active -> Glass.Accent
        else -> Glass.Text
    }
    val color by animateColorAsState(target, label = "topColor")
    val iconModifier = Modifier.shadow(0.dp)
    when (item) {
        TopItem.FLASH -> GlassIcon(
            when (s.flash) {
                FlashMode.OFF -> IconKind.FLASH_OFF
                FlashMode.AUTO -> IconKind.FLASH_AUTO
                FlashMode.ON -> IconKind.FLASH_ON
            },
            color,
            iconModifier,
        )
        TopItem.LIVE -> GlassIcon(if (active || !enabled) IconKind.LIVE else IconKind.LIVE_OFF, color, iconModifier)
        TopItem.TIMER -> Box(contentAlignment = Alignment.Center) {
            GlassIcon(IconKind.TIMER, color, iconModifier)
            if (s.timer != TimerSetting.OFF) {
                Text(
                    "${s.timer.seconds}",
                    style = capsStyle(8.sp, color),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(start = 18.dp),
                )
            }
        }
        TopItem.NIGHT -> GlassIcon(IconKind.MOON, color, iconModifier)
        TopItem.ASPECT -> BracketBadge(Modifier.size(width = 30.dp, height = 26.dp), color) {
            Text(s.aspect.label, style = capsStyle(8.sp, color).copy(letterSpacing = 0.sp))
        }
        TopItem.FILTER -> GlassIcon(IconKind.FILTERS, color, iconModifier)
        TopItem.LUT -> OutlinedBadge("LUT", color)
        TopItem.HDR -> GlassIcon(IconKind.HDR, color, iconModifier)
        TopItem.GUIDES -> GlassIcon(IconKind.GUIDES, color, iconModifier)
        TopItem.EXPOSURE -> GlassIcon(IconKind.EXPOSURE, color, iconModifier)
        TopItem.STABILIZATION -> GlassIcon(IconKind.STABILIZATION, color, iconModifier)
        TopItem.VIDEO_FORMAT -> BracketBadge(Modifier.size(width = 32.dp, height = 28.dp), color) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(s.resolution.label, style = capsStyle(9.sp, color).copy(letterSpacing = 0.sp, lineHeight = 9.sp))
                Text("${s.frameRate.fps}", style = capsStyle(6.sp, color).copy(letterSpacing = 0.sp, lineHeight = 6.sp))
            }
        }
        TopItem.LOG -> OutlinedBadge("LOG", color)
    }
}

private fun isActive(item: TopItem, s: CameraUiState): Boolean = when (item) {
    TopItem.FLASH -> s.flash != FlashMode.OFF
    TopItem.LIVE -> s.live && s.mode != CaptureMode.NIGHT
    TopItem.TIMER -> s.timer != TimerSetting.OFF
    TopItem.NIGHT -> s.night
    TopItem.ASPECT -> s.aspect != io.github.aizenprivai.glasscam.model.AspectRatio.THREE_FOUR
    TopItem.FILTER -> s.filter != Filter.NONE
    TopItem.LUT -> s.lutEnabled
    TopItem.HDR -> s.hdr
    TopItem.GUIDES -> s.guides
    TopItem.EXPOSURE -> s.exposureEv != 0f
    TopItem.STABILIZATION -> s.stabilization
    TopItem.VIDEO_FORMAT -> false
    TopItem.LOG -> s.fakeLog
}

private fun isEnabled(item: TopItem, s: CameraUiState): Boolean = when (item) {
    TopItem.LIVE -> s.mode != CaptureMode.NIGHT
    TopItem.HDR -> s.hdrAvailable
    TopItem.NIGHT -> s.nightAvailable
    else -> true
}
