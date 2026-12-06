package io.github.aizenprivai.glasscam.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.aizenprivai.glasscam.CameraActions
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.CaptureMode
import io.github.aizenprivai.glasscam.model.Panel
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the camera screen in the states shown in the reference screenshots, over a
 * generated marble picture standing in for the camera feed. Images land in
 * app/build/outputs/roborazzi/ (run with -Proborazzi.test.record=true).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h873dp-xxhdpi")
class CameraScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun capture(name: String, state: CameraUiState, thumbnail: ImageBitmap? = marbleThumb) {
        compose.setContent { Screen(state, thumbnail) }
        compose.mainClock.advanceTimeBy(1500)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Composable
    private fun Screen(state: CameraUiState, thumbnail: ImageBitmap?) {
        CameraScreen(state, thumbnail, object : CameraActions {}, "test") { modifier ->
            Image(marble, null, modifier, contentScale = ContentScale.Crop)
        }
    }

    @Test fun photo() = capture("01_photo", CameraUiState())

    @Test fun photoZoomWheel() = capture("02_photo_zoom_wheel", CameraUiState(zoom = 2.4f, baseFocalMm = 26f, zoomWheelOpen = true))

    @Test fun videoFormatPanel() = capture("03_video_format", CameraUiState(mode = CaptureMode.VIDEO, panel = Panel.FORMAT))

    @Test fun portrait() = capture("04_portrait", CameraUiState(mode = CaptureMode.PORTRAIT))

    @Test fun night() = capture("05_night", CameraUiState(mode = CaptureMode.NIGHT))

    @Test fun video() = capture("06_video_recording", CameraUiState(mode = CaptureMode.VIDEO, recording = true, recordingSeconds = 12))

    @Test fun toolsGrid() = capture("07_tools_grid", CameraUiState(panel = Panel.TOOLS))

    @Test fun toolsEdit() = capture("08_tools_edit", CameraUiState(panel = Panel.TOOLS, editingShortcuts = true))

    @Test fun cinematic() = capture("09_cinematic", CameraUiState(mode = CaptureMode.CINEMATIC, aperture = 2.8f))

    @Test fun pro() = capture("10_pro", CameraUiState(mode = CaptureMode.PRO, aspect = io.github.aizenprivai.glasscam.model.AspectRatio.THREE_FOUR))

    @Test fun settingsPanel() = capture("11_settings", CameraUiState(panel = Panel.SETTINGS, guides = true))

    @Test fun portraitOnGpu() = capture("12_portrait_gpu", CameraUiState(mode = CaptureMode.PORTRAIT, depthAccelerator = "GPU", minZoom = 0.6f))

    companion object {
        /** Grey veined marble, so the frosted glass has something to blur. */
        private val marbleBitmap: Bitmap by lazy {
            val w = 540
            val h = 960
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val u = x / 90.0
                    val v = y / 90.0
                    val turbulence = sin(u * 1.7 + sin(v * 0.9) * 2.0) + 0.5 * sin(u * 3.1 - v * 2.3) +
                        0.25 * sin(u * 7.7 + v * 5.3)
                    val vein = abs(sin((u + v * 1.6) * 1.3 + turbulence * 1.8))
                    val tone = (150 + 70 * vein - 35 * (1 - vein) * (1 - vein)).toInt().coerceIn(0, 255)
                    val r = (tone * 0.98).toInt()
                    val g = (tone * 0.95).toInt()
                    val b = (tone * 0.92).toInt()
                    pixels[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        }
        val marble: ImageBitmap by lazy { marbleBitmap.asImageBitmap() }
        val marbleThumb: ImageBitmap by lazy { Bitmap.createScaledBitmap(marbleBitmap, 96, 96, true).asImageBitmap() }
    }
}
