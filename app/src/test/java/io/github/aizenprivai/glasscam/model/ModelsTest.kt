package io.github.aizenprivai.glasscam.model

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {
    @Test
    fun photoTopBarIsTheSpecOrder() {
        assertEquals(
            listOf(TopItem.FLASH, TopItem.LIVE, TopItem.TIMER, TopItem.ASPECT, TopItem.FILTER, TopItem.LUT),
            topBarItems(CameraUiState(mode = CaptureMode.PHOTO)),
        )
    }

    @Test
    fun nightReplacesTimerWithMoon() {
        val items = topBarItems(CameraUiState(mode = CaptureMode.NIGHT))
        assertEquals(TopItem.NIGHT, items[2])
        assertFalse(TopItem.TIMER in items)
    }

    @Test
    fun videoAndCinematicShareTheVideoBar() {
        val expected = listOf(
            TopItem.FLASH, TopItem.STABILIZATION, TopItem.ASPECT, TopItem.VIDEO_FORMAT, TopItem.LUT, TopItem.LOG,
        )
        assertEquals(expected, topBarItems(CameraUiState(mode = CaptureMode.VIDEO)))
        assertEquals(expected, topBarItems(CameraUiState(mode = CaptureMode.CINEMATIC)))
    }

    @Test
    fun zoomLabelsFollowTheLocale() {
        assertEquals("2,4×", ZoomMath.zoomLabel(2.4f, Locale.FRANCE))
        assertEquals("2.4×", ZoomMath.zoomLabel(2.4f, Locale.US))
        assertEquals("1×", ZoomMath.zoomLabel(1.02f, Locale.US))
        assertEquals("0,7", ZoomMath.presetLabel(0.7f, false, Locale.FRANCE))
    }

    @Test
    fun focalLengthScalesWithZoom() {
        assertEquals(24, ZoomMath.focalMm(1f, 24f))
        assertEquals(60, ZoomMath.focalMm(2.5f, 24f))
        assertEquals(62, ZoomMath.focalMm(2.4f, 26f))
    }

    @Test
    fun dragDoublesZoomPerStepAndClamps() {
        assertEquals(2f, ZoomMath.dragZoom(1f, -100f, 100f, 0.5f, 10f), 1e-4f)
        assertEquals(0.5f, ZoomMath.dragZoom(1f, 300f, 100f, 0.5f, 10f), 1e-4f)
    }

    @Test
    fun nearestPresetUsesLogDistance() {
        assertEquals(2f, ZoomMath.nearestPreset(2.4f))
        assertEquals(3f, ZoomMath.nearestPreset(2.6f))
        assertEquals(0.7f, ZoomMath.nearestPreset(0.8f))
    }

    @Test
    fun apertureSliderRoundTrips() {
        assertEquals(1.4f, ApertureMath.fromSlider(0f), 1e-4f)
        assertEquals(16f, ApertureMath.fromSlider(1f), 1e-3f)
        assertEquals(2.0f, ApertureMath.fromSlider(ApertureMath.toSlider(2.0f)), 1e-4f)
        assertEquals("f/2.0", ApertureMath.label(2.0f, Locale.FRANCE))
        assertTrue(ApertureMath.blurStrength(1.4f) > ApertureMath.blurStrength(8f))
    }

    @Test
    fun filterMatricesKeepWhiteForNeutralFilters() {
        for (f in listOf(Filter.NONE, Filter.MONO)) {
            val m = f.matrix
            for (row in 0 until 3) {
                val white = m[row * 4] + m[row * 4 + 1] + m[row * 4 + 2] + m[row * 4 + 3]
                assertEquals("${f.name} row $row", 1f, white, 1e-4f)
            }
        }
    }

    @Test
    fun zoomStopsStartAtTheUltraWideLens() {
        // Xiaomi 15T: 15 mm ultra-wide behind a 23 mm main camera reports a 0.6 minimum zoom.
        assertEquals(listOf(0.6f, 1f, 2f, 3f, 5f), ZoomMath.presets(0.6f))
        assertEquals(listOf(0.6f, 1f, 2f, 3f, 5f), ZoomMath.presets(0.55f))
        assertEquals(listOf(0.5f, 1f, 2f, 3f, 5f), ZoomMath.presets(0.5f))
        assertEquals(listOf(1f, 2f, 3f, 5f), ZoomMath.presets(1f))
    }
}
