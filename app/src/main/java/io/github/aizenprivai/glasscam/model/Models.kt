package io.github.aizenprivai.glasscam.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** Capture modes, in the order the mode carousel shows them. */
enum class CaptureMode(val label: String) {
    CINEMATIC("CINEMATIC"),
    VIDEO("VIDEO"),
    PHOTO("PHOTO"),
    PORTRAIT("PORTRAIT"),
    NIGHT("NIGHT"),
    PRO("PRO"),
    ;

    /** Modes that record video: the shutter turns red. */
    val isVideo: Boolean get() = this == CINEMATIC || this == VIDEO

    /** Modes that show the depth (bokeh) control. */
    val hasDepth: Boolean get() = this == PORTRAIT || this == CINEMATIC
}

/** Video resolutions offered in the FORMAT panel. */
enum class VideoResolution(val label: String) {
    R720("720p"),
    HD("HD"),
    R2K("2K"),
    R4K("4K"),
}

enum class FrameRate(val fps: Int) {
    FPS24(24),
    FPS30(30),
    FPS60(60),
}

enum class FlashMode { OFF, AUTO, ON }

/** Photo aspect ratios: width over height of the portrait frame. */
enum class AspectRatio(val label: String, val ratio: Float) {
    THREE_FOUR("3:4", 3f / 4f),
    NINE_SIXTEEN("9:16", 9f / 16f),
    SQUARE("1:1", 1f),
    ;

    fun next(): AspectRatio = entries[(ordinal + 1) % entries.size]
}

enum class TimerSetting(val seconds: Int) {
    OFF(0),
    THREE(3),
    TEN(10),
    ;

    fun next(): TimerSetting = entries[(ordinal + 1) % entries.size]
}

/**
 * Colour filters, as a 4×4 colour matrix (row-major, applied to RGB1) used by the GL effect.
 */
enum class Filter(val label: String, val matrix: FloatArray) {
    NONE(
        "Original",
        floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f),
    ),
    VIVID(
        "Vivid",
        saturation(1.35f, contrast = 1.08f),
    ),
    WARM(
        "Warm",
        floatArrayOf(1.08f, 0f, 0f, 0.02f, 0f, 1.0f, 0f, 0.01f, 0f, 0f, 0.88f, -0.02f, 0f, 0f, 0f, 1f),
    ),
    COOL(
        "Cool",
        floatArrayOf(0.9f, 0f, 0f, -0.02f, 0f, 1.0f, 0f, 0f, 0f, 0f, 1.1f, 0.03f, 0f, 0f, 0f, 1f),
    ),
    MONO(
        "Mono",
        saturation(0f, contrast = 1.0f),
    ),
    NOIR(
        "Noir",
        saturation(0f, contrast = 1.35f),
    ),
    ;
}

/** Saturation and contrast around mid-grey, using Rec.709 luma weights. */
private fun saturation(s: Float, contrast: Float): FloatArray {
    val lr = 0.2126f * (1 - s)
    val lg = 0.7152f * (1 - s)
    val lb = 0.0722f * (1 - s)
    val off = 0.5f * (1 - contrast)
    return floatArrayOf(
        (lr + s) * contrast, lg * contrast, lb * contrast, off,
        lr * contrast, (lg + s) * contrast, lb * contrast, off,
        lr * contrast, lg * contrast, (lb + s) * contrast, off,
        0f, 0f, 0f, 1f,
    )
}

/** The 12 tiles of the quick tools grid, row by row. */
enum class Tool(val label: String) {
    FLASH("FLASH"),
    LIVE("LIVE"),
    ASPECT("ASPECT"),
    HDR("HDR"),
    EXPOSURE("EXPOSURE"),
    GUIDES("GUIDES"),
    TIMER("TIMER"),
    FILTER("FILTER"),
    GLASS("GLASS"),
    TOOLS("TOOLS"),
    WATERMARK("WATERMARK"),
    ABOUT("ABOUT"),
}

/** Items that can appear in the floating top bar. */
enum class TopItem {
    FLASH,
    LIVE,
    TIMER,
    NIGHT,
    ASPECT,
    FILTER,
    LUT,
    HDR,
    GUIDES,
    EXPOSURE,
    STABILIZATION,
    VIDEO_FORMAT,
    LOG,
}

/** Overlay panels; only one is open at a time. */
enum class Panel { NONE, FORMAT, TOOLS, EXPOSURE, FILTERS, GLASS, SETTINGS, ABOUT }

enum class Lens { BACK, FRONT }

/** Manual controls of PRO mode; `null` means automatic. */
data class ProSettings(
    val iso: Int? = null,
    val shutterNs: Long? = null,
    val whiteBalanceK: Int? = null,
    val focus: Float? = null,
)

/** Appearance of the Liquid Glass material, adjustable from the GLASS tile. */
data class GlassSettings(
    val blur: Float = 1f,
    val tint: Float = 0.45f,
    val lens: Boolean = true,
)

/** The whole state the camera screen draws from. */
data class CameraUiState(
    val mode: CaptureMode = CaptureMode.PHOTO,
    val flash: FlashMode = FlashMode.OFF,
    val live: Boolean = true,
    val hdr: Boolean = false,
    val night: Boolean = true,
    val aspect: AspectRatio = AspectRatio.NINE_SIXTEEN,
    val timer: TimerSetting = TimerSetting.OFF,
    val filter: Filter = Filter.NONE,
    val guides: Boolean = false,
    val watermark: Boolean = false,
    val exposureEv: Float = 0f,
    val stabilization: Boolean = true,
    /** 10-bit HLG video, where the camera offers it. */
    val hdrVideo: Boolean = false,
    val resolution: VideoResolution = VideoResolution.R4K,
    val frameRate: FrameRate = FrameRate.FPS60,
    val lutName: String? = null,
    val lutEnabled: Boolean = false,
    val fakeLog: Boolean = false,
    val zoom: Float = 1f,
    val minZoom: Float = 0.7f,
    val maxZoom: Float = 10f,
    val baseFocalMm: Float = 24f,
    val zoomWheelOpen: Boolean = false,
    val aperture: Float = 2.0f,
    val aiDepth: Boolean = true,
    val depthAvailable: Boolean = true,
    val showDepthMap: Boolean = false,
    val lens: Lens = Lens.BACK,
    val panel: Panel = Panel.NONE,
    val editingShortcuts: Boolean = false,
    val photoShortcuts: List<TopItem> = DEFAULT_PHOTO_SHORTCUTS,
    val glass: GlassSettings = GlassSettings(),
    val pro: ProSettings = ProSettings(),
    val haptics: Boolean = true,
    val mirrorFront: Boolean = true,
    /** Horizon level shown with the guides. */
    val level: Boolean = true,
    /** Volume keys take the photo or start/stop the video. */
    val volumeShutter: Boolean = true,
    /** Diagonal stripes over overexposed areas (viewfinder only). */
    val zebra: Boolean = false,
    /** Yellow outline on the sharpest edges, to judge focus (viewfinder only). */
    val peaking: Boolean = false,
    val recording: Boolean = false,
    val recordingSeconds: Int = 0,
    val countdown: Int? = null,
    val switching: Boolean = false,
    val supportedResolutions: Set<VideoResolution> = VideoResolution.entries.toSet(),
    val supportedFrameRates: Set<FrameRate> = FrameRate.entries.toSet(),
    val hdrAvailable: Boolean = true,
    val nightAvailable: Boolean = true,
    val hdrVideoAvailable: Boolean = false,
    /** What runs the depth model: "GPU", "CPU", or null before it loads. */
    val depthAccelerator: String? = null,
    val message: String? = null,
) {
    /** Tool tiles shown in yellow. */
    fun isActive(tool: Tool): Boolean = when (tool) {
        Tool.FLASH -> flash != FlashMode.OFF
        Tool.LIVE -> live && mode != CaptureMode.NIGHT
        Tool.ASPECT -> aspect != AspectRatio.THREE_FOUR
        Tool.HDR -> hdr
        Tool.EXPOSURE -> exposureEv != 0f
        Tool.GUIDES -> guides
        Tool.TIMER -> timer != TimerSetting.OFF
        Tool.FILTER -> filter != Filter.NONE
        Tool.GLASS -> panel == Panel.GLASS
        Tool.TOOLS -> panel == Panel.SETTINGS
        Tool.WATERMARK -> watermark
        Tool.ABOUT -> false
    }
}

/** Photo-mode top bar from the spec: flash, live, timer, ratio, filters, LUT. */
val DEFAULT_PHOTO_SHORTCUTS = listOf(
    TopItem.FLASH,
    TopItem.LIVE,
    TopItem.TIMER,
    TopItem.ASPECT,
    TopItem.FILTER,
    TopItem.LUT,
)

/** Items the user may pin to the photo top bar with "Edit". */
val PINNABLE_ITEMS = listOf(
    TopItem.FLASH,
    TopItem.LIVE,
    TopItem.TIMER,
    TopItem.ASPECT,
    TopItem.FILTER,
    TopItem.LUT,
    TopItem.HDR,
    TopItem.GUIDES,
    TopItem.EXPOSURE,
)

/** Maximum number of shortcuts in the top bar. */
const val MAX_SHORTCUTS = 6

/**
 * What the top bar shows for [state]'s mode.
 * - Photo, portrait, pro: the user's shortcuts (by default the spec's six).
 * - Night: the timer becomes the moon (night mode toggle); live stays but is greyed out by the UI.
 * - Video and cinematic: flash, stabilisation, ratio, format badge, LUT, LOG.
 */
fun topBarItems(state: CameraUiState): List<TopItem> = when {
    state.mode.isVideo -> listOf(
        TopItem.FLASH,
        TopItem.STABILIZATION,
        TopItem.ASPECT,
        TopItem.VIDEO_FORMAT,
        TopItem.LUT,
        TopItem.LOG,
    )
    state.mode == CaptureMode.NIGHT -> state.photoShortcuts.map { if (it == TopItem.TIMER) TopItem.NIGHT else it }
        .let { if (TopItem.NIGHT in it) it else listOf(TopItem.NIGHT) + it.take(MAX_SHORTCUTS - 1) }
    else -> state.photoShortcuts
}

/** Zoom and focal-length maths for the zoom wheel. */
object ZoomMath {
    /** The quick zoom stops above the shutter (the ultra-wide stop follows the phone, see [presets]). */
    val PRESETS = listOf(0.7f, 1f, 2f, 3f, 5f)

    /**
     * The stops for a camera whose zoom goes down to [minZoom]: its ultra-wide lens exactly
     * (0.6 on a 15 mm ultra-wide behind a 23 mm main camera), then 1×, 2×, 3× and 5×.
     */
    fun presets(minZoom: Float): List<Float> {
        // One decimal, never below what the camera can do (0.6 stays 0.6, 0.55 becomes 0.6).
        var stop = (minZoom * 10f).roundToInt() / 10f
        if (stop < minZoom - 0.001f) stop += 0.1f
        val wide = if (minZoom < 0.95f) listOf(stop) else emptyList()
        return wide + listOf(1f, 2f, 3f, 5f)
    }

    /** 35 mm-equivalent focal length for a zoom ratio. */
    fun focalMm(zoom: Float, baseFocalMm: Float): Int = (zoom * baseFocalMm).roundToInt()

    /** "2,4×" style label: one decimal unless whole, locale decimal separator. */
    fun zoomLabel(zoom: Float, locale: Locale = Locale.getDefault()): String {
        val rounded = (zoom * 10).roundToInt() / 10f
        return if (abs(rounded - rounded.roundToInt()) < 0.001f) {
            "${rounded.roundToInt()}×"
        } else {
            String.format(locale, "%.1f×", rounded)
        }
    }

    /** Label of a preset stop: "0,7", "1×" when active, else "2". */
    fun presetLabel(preset: Float, active: Boolean, locale: Locale = Locale.getDefault()): String {
        val base = if (preset < 1f) String.format(locale, "%.1f", preset) else preset.roundToInt().toString()
        return if (active) "$base×" else base
    }

    /** The preset closest to [zoom] (in log space), which is the one highlighted. */
    fun nearestPreset(zoom: Float, presets: List<Float> = PRESETS): Float =
        presets.minBy { abs(ln(it) - ln(zoom)) }

    /** Applies a horizontal drag on the wheel: [pxPerDoubling] pixels double or halve the zoom. */
    fun dragZoom(zoom: Float, dragPx: Float, pxPerDoubling: Float, min: Float, max: Float): Float {
        val next = zoom * 2f.pow(-dragPx / pxPerDoubling)
        return next.coerceIn(min, max)
    }
}

/** Simulated aperture: the bokeh slider position (0..1) maps log-linearly to f/1.4 … f/16. */
object ApertureMath {
    const val MIN_F = 1.4f
    const val MAX_F = 16f

    fun fromSlider(t: Float): Float = MIN_F * (MAX_F / MIN_F).pow(t.coerceIn(0f, 1f))

    fun toSlider(f: Float): Float = (ln(f.coerceIn(MIN_F, MAX_F) / MIN_F) / ln(MAX_F / MIN_F))

    /** Blur strength 0..1 used by the depth shader: wide aperture blurs most. */
    fun blurStrength(f: Float): Float = 1f - toSlider(f)

    fun label(f: Float, locale: Locale = Locale.getDefault()): String =
        if (f >= 10f) "f/${f.roundToInt()}" else "f/" + String.format(locale, "%.1f", f).replace(',', '.')
}
