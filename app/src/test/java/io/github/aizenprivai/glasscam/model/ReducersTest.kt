package io.github.aizenprivai.glasscam.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReducersTest {
    private val base = CameraUiState()

    @Test
    fun flashCyclesOffAutoOn() {
        val a = base.onTool(Tool.FLASH)
        val b = a.onTool(Tool.FLASH)
        val c = b.onTool(Tool.FLASH)
        assertEquals(listOf(FlashMode.AUTO, FlashMode.ON, FlashMode.OFF), listOf(a.flash, b.flash, c.flash))
    }

    @Test
    fun liveCannotBeToggledInNight() {
        val night = base.copy(mode = CaptureMode.NIGHT, live = true)
        val after = night.onTool(Tool.LIVE)
        assertTrue(after.live)
        assertNotNull(after.message)
    }

    @Test
    fun videoAspectSkipsSquare() {
        val video = base.copy(mode = CaptureMode.VIDEO, aspect = AspectRatio.THREE_FOUR)
        assertEquals(AspectRatio.NINE_SIXTEEN, video.onTopItem(TopItem.ASPECT).aspect)
        assertEquals(AspectRatio.THREE_FOUR, video.copy(aspect = AspectRatio.NINE_SIXTEEN).onTopItem(TopItem.ASPECT).aspect)
    }

    @Test
    fun modeChangeBlursAndClosesPanels() {
        val s = base.copy(panel = Panel.TOOLS, zoomWheelOpen = true).withMode(CaptureMode.VIDEO)
        assertEquals(CaptureMode.VIDEO, s.mode)
        assertTrue(s.switching)
        assertEquals(Panel.NONE, s.panel)
        assertFalse(s.zoomWheelOpen)
    }

    @Test
    fun modeIsLockedWhileRecording() {
        val s = base.copy(mode = CaptureMode.VIDEO, recording = true)
        assertEquals(CaptureMode.VIDEO, s.withMode(CaptureMode.PHOTO).mode)
    }

    @Test
    fun lutBadgeOpensFormatUntilALutExists() {
        assertEquals(Panel.FORMAT, base.onTopItem(TopItem.LUT).panel)
        val withLut = base.copy(lutName = "Restore")
        assertTrue(withLut.onTopItem(TopItem.LUT).lutEnabled)
    }

    @Test
    fun pinningRespectsLimits() {
        val full = base.copy(photoShortcuts = DEFAULT_PHOTO_SHORTCUTS)
        assertEquals(6, full.togglePinned(TopItem.HDR).photoShortcuts.size)
        assertNotNull(full.togglePinned(TopItem.HDR).message)
        val fewer = full.togglePinned(TopItem.LUT)
        assertFalse(TopItem.LUT in fewer.photoShortcuts)
        assertTrue(TopItem.HDR in fewer.togglePinned(TopItem.HDR).photoShortcuts)
        val one = base.copy(photoShortcuts = listOf(TopItem.FLASH))
        assertEquals(listOf(TopItem.FLASH), one.togglePinned(TopItem.FLASH).photoShortcuts)
    }

    @Test
    fun unsupportedFormatIsRefused() {
        val s = base.copy(supportedResolutions = setOf(VideoResolution.HD), resolution = VideoResolution.HD)
        val after = s.withResolution(VideoResolution.R4K)
        assertEquals(VideoResolution.HD, after.resolution)
        assertNotNull(after.message)
    }
}
