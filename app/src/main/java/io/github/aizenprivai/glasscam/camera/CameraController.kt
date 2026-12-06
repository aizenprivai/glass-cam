package io.github.aizenprivai.glasscam.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.util.Log
import android.util.Range
import android.util.SizeF
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import io.github.aizenprivai.glasscam.CameraViewModel
import io.github.aizenprivai.glasscam.depth.DepthEstimator
import io.github.aizenprivai.glasscam.model.ApertureMath
import io.github.aizenprivai.glasscam.model.AspectRatio
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.CaptureMode
import io.github.aizenprivai.glasscam.model.CubeLut
import io.github.aizenprivai.glasscam.model.FlashMode
import io.github.aizenprivai.glasscam.model.FrameRate
import io.github.aizenprivai.glasscam.model.Lens
import io.github.aizenprivai.glasscam.model.ProSettings
import io.github.aizenprivai.glasscam.model.VideoResolution
import java.io.File
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Drives CameraX from the screen state: binds the use cases each mode needs, keeps zoom,
 * flash, exposure, manual controls and the GL effect in step with the state, and performs
 * captures.
 *
 * Use cases are rebound only when something that needs a new session changes ([BindKey]);
 * the screen blurs the viewfinder meanwhile.
 */
class CameraController(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val previewView: PreviewView,
    private val vm: CameraViewModel,
) {
    private val main = ContextCompat.getMainExecutor(context)
    private val io = Executors.newSingleThreadExecutor { Thread(it, "GlassCamIO") }
    private val processor = GlEffectProcessor()
    private var depth: DepthEstimator? = null

    private var provider: ProcessCameraProvider? = null
    private var extensions: ExtensionsManager? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var liveCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var boundKey: BindKey? = null
    private var effectActive = false
    private var lastState: CameraUiState? = null
    private var lutName: String? = null

    /** What requires rebinding the camera session. */
    private data class BindKey(
        val mode: CaptureMode,
        val lens: Lens,
        val aspect: AspectRatio,
        val resolution: VideoResolution,
        val frameRate: FrameRate,
        val stabilization: Boolean,
        val live: Boolean,
        val hdr: Boolean,
        val night: Boolean,
    )

    private fun CameraUiState.bindKey() = BindKey(
        mode = mode,
        lens = lens,
        aspect = if (aspect == AspectRatio.SQUARE) AspectRatio.THREE_FOUR else aspect,
        resolution = if (mode.isVideo) resolution else VideoResolution.R4K,
        frameRate = if (mode.isVideo) frameRate else FrameRate.FPS30,
        stabilization = mode.isVideo && stabilization,
        live = mode == CaptureMode.PHOTO && live,
        hdr = mode == CaptureMode.PHOTO && hdr,
        night = mode == CaptureMode.NIGHT && night,
    )

    suspend fun start() {
        val p = ProcessCameraProvider.getInstance(context).await()
        provider = p
        extensions = try {
            ExtensionsManager.getInstanceAsync(context, p).await()
        } catch (e: Exception) {
            Log.w(TAG, "Extensions unavailable", e)
            null
        }
        val estimator = DepthEstimator(context) { frame -> processor.setDepth(frame) }
        depth = estimator
        vm.onDepthModel(estimator.isAvailable)
        lastState?.let { apply(it) }
    }

    /** Brings the camera in line with [state]; call on every state change. */
    fun apply(state: CameraUiState) {
        val previous = lastState
        lastState = state
        if (provider == null) return
        val key = state.bindKey()
        if (key != boundKey) bind(state, key)
        val cam = camera ?: return

        if (previous == null || previous.zoom != state.zoom || boundKey == key && previous.mode != state.mode) {
            cam.cameraControl.setZoomRatio(state.zoom)
        }
        imageCapture?.flashMode = when (state.flash) {
            FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
            FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashMode.ON -> ImageCapture.FLASH_MODE_ON
        }
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(state.mode.isVideo && state.flash == FlashMode.ON)
        }
        val exposure = cam.cameraInfo.exposureState
        if (exposure.isExposureCompensationSupported) {
            val step = exposure.exposureCompensationStep.toFloat()
            val index = (state.exposureEv / step).roundToInt()
                .coerceIn(exposure.exposureCompensationRange.lower, exposure.exposureCompensationRange.upper)
            if (index != exposure.exposureCompensationIndex) cam.cameraControl.setExposureCompensationIndex(index)
        }
        if (previous?.pro != state.pro || previous.mode != state.mode) applyPro(cam, state)
        updateEffect(state)
    }

    private fun updateEffect(state: CameraUiState) {
        if (state.lutName != lutName) {
            lutName = state.lutName
            val name = state.lutName
            io.execute {
                val lut = name?.let { loadLut(context, it) }
                processor.setLut(lut)
            }
        }
        val depthOn = state.mode.hasDepth && state.aiDepth && state.depthAvailable && effectActive
        processor.params = EffectParams(
            filter = state.filter,
            lutEnabled = state.lutEnabled,
            fakeLog = state.fakeLog && state.mode.isVideo,
            blur = if (depthOn) ApertureMath.blurStrength(state.aperture) else 0f,
            showDepthMap = depthOn && state.showDepthMap,
        )
        val estimator = depth
        processor.depthListener = if (depthOn && estimator != null) {
            DepthInputListener { rgba, w, h, m -> estimator.submit(rgba, w, h, m) }
        } else {
            null
        }
        if (!depthOn) processor.setDepth(null)
    }

    @SuppressLint("RestrictedApi")
    @OptIn(ExperimentalCamera2Interop::class)
    private fun bind(state: CameraUiState, key: BindKey) {
        val p = provider ?: return
        if (recording != null) return
        p.unbindAll()
        camera = null
        imageCapture = null
        videoCapture = null
        liveCapture = null

        val base = if (key.lens == Lens.BACK) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
        if (!p.hasCamera(base)) {
            vm.showMessage("No ${key.lens.name.lowercase()} camera")
            vm.onSwitchDone()
            return
        }
        val ext = extensions
        val extensionMode = when {
            key.night && ext?.isExtensionAvailable(base, ExtensionMode.NIGHT) == true -> ExtensionMode.NIGHT
            key.hdr && ext?.isExtensionAvailable(base, ExtensionMode.HDR) == true -> ExtensionMode.HDR
            else -> null
        }
        val selector = if (extensionMode != null && ext != null) {
            ext.getExtensionEnabledCameraSelector(base, extensionMode)
        } else {
            base
        }
        val ratio = if (key.aspect == AspectRatio.THREE_FOUR) {
            androidx.camera.core.AspectRatio.RATIO_4_3
        } else {
            androidx.camera.core.AspectRatio.RATIO_16_9
        }
        val ratioStrategy = AspectRatioStrategy(ratio, AspectRatioStrategy.FALLBACK_RULE_AUTO)

        val previewBuilder = Preview.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(ratioStrategy).build())
        if (key.mode == CaptureMode.NIGHT && extensionMode == null) {
            // Night without the vendor extension: let auto-exposure use long frames.
            Camera2Interop.Extender(previewBuilder)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(8, 30))
        }
        val preview = previewBuilder.build().also { it.surfaceProvider = previewView.surfaceProvider }

        val useCases = mutableListOf<UseCase>(preview)
        if (key.mode.isVideo) {
            val info = p.getCameraInfo(base)
            val caps = Recorder.getVideoCapabilities(info)
            val quality = key.resolution.quality()
            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(quality)))
                .setAspectRatio(ratio)
                .build()
            val builder = VideoCapture.Builder(recorder)
                .setTargetFrameRate(Range(key.frameRate.fps, key.frameRate.fps))
            if (key.stabilization && caps.isStabilizationSupported) builder.setVideoStabilizationEnabled(true)
            videoCapture = builder.build().also { useCases += it }
        } else {
            val capture = ImageCapture.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(ratioStrategy)
                        .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                        .build(),
                )
                .setCaptureMode(
                    if (key.mode == CaptureMode.NIGHT || key.mode == CaptureMode.PRO) {
                        ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    } else {
                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                    },
                )
                .build()
            imageCapture = capture
            useCases += capture
            if (key.live && extensionMode == null) {
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                    .build()
                liveCapture = VideoCapture.withOutput(recorder).also { useCases += it }
            }
        }

        // Effect targets CameraX accepts: PREVIEW|VIDEO_CAPTURE for video, all three for photo.
        val targets = if (key.mode.isVideo) {
            CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE
        } else {
            CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE or CameraEffect.IMAGE_CAPTURE
        }
        val attempts = buildList {
            if (extensionMode == null) add(useCases to targets)
            if (extensionMode == null) add(useCases to (CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE))
            add(useCases to 0)
            if (liveCapture != null) add(useCases.filter { it !== liveCapture } to 0)
        }
        for ((cases, effectTargets) in attempts) {
            try {
                val group = UseCaseGroup.Builder().apply {
                    cases.forEach { addUseCase(it) }
                    previewView.viewPort?.let { setViewPort(it) }
                    if (effectTargets != 0) addEffect(GlassCamEffect(effectTargets, processor))
                }.build()
                val cam = p.bindToLifecycle(owner, selector, group)
                camera = cam
                effectActive = effectTargets != 0
                if (liveCapture != null && cases.none { it === liveCapture }) liveCapture = null
                break
            } catch (e: Exception) {
                Log.w(TAG, "Bind failed (effect targets $effectTargets, ${cases.size} use cases)", e)
                p.unbindAll()
            }
        }
        val cam = camera
        if (cam == null) {
            vm.showMessage("Camera unavailable")
            vm.onSwitchDone()
            return
        }
        boundKey = key
        processor.uprightRotation = cam.cameraInfo.sensorRotationDegrees
        reportCapabilities(cam, base, p)
        cam.cameraControl.setZoomRatio(state.zoom)
        if (key.live && liveCapture == null) vm.showMessage("Live photo isn't supported with this setup")
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun reportCapabilities(cam: Camera, base: CameraSelector, p: ProcessCameraProvider) {
        val info = cam.cameraInfo
        val zoom = info.zoomState.value
        val caps = Recorder.getVideoCapabilities(info)
        val qualities = caps.getSupportedQualities(DynamicRange.SDR)
        val resolutions = VideoResolution.entries.filter { it.quality() in qualities }.toSet()
        val ranges = info.supportedFrameRateRanges
        val rates = FrameRate.entries.filter { f -> ranges.any { it.upper >= f.fps && it.lower <= f.fps } }.toSet()
        val ext = extensions
        vm.onCameraReady(
            minZoom = zoom?.minZoomRatio ?: 1f,
            maxZoom = zoom?.maxZoomRatio ?: 8f,
            baseFocalMm = equivalentFocal(info),
            resolutions = resolutions,
            frameRates = rates,
            hdrAvailable = ext?.isExtensionAvailable(base, ExtensionMode.HDR) == true,
            nightAvailable = true,
        )
    }

    /** 35 mm-equivalent focal length of the main lens at zoom 1×. */
    @OptIn(ExperimentalCamera2Interop::class)
    private fun equivalentFocal(info: androidx.camera.core.CameraInfo): Float = try {
        val c2 = Camera2CameraInfo.from(info)
        val focal = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.minOrNull()
        val sensor: SizeF? = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        if (focal != null && sensor != null) {
            val crop = hypot(36.0, 24.0) / hypot(sensor.width.toDouble(), sensor.height.toDouble())
            // A logical multi-camera reports its widest lens; 1× is the main one.
            val intrinsic = info.intrinsicZoomRatio.takeIf { it > 0f } ?: 1f
            (focal * crop * intrinsic).toFloat().coerceIn(13f, 40f)
        } else {
            24f
        }
    } catch (e: Exception) {
        24f
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyPro(cam: Camera, state: CameraUiState) {
        val control = Camera2CameraControl.from(cam.cameraControl)
        val pro: ProSettings = if (state.mode == CaptureMode.PRO) state.pro else ProSettings()
        val options = CaptureRequestOptions.Builder()
        val manualExposure = pro.iso != null || pro.shutterNs != null
        if (manualExposure) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            options.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, pro.iso ?: 200)
            options.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, pro.shutterNs ?: 16_666_666L)
        }
        if (pro.whiteBalanceK != null) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, awbFor(pro.whiteBalanceK))
        }
        if (pro.focus != null) {
            options.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            options.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, pro.focus * 10f)
        }
        control.setCaptureRequestOptions(options.build())
    }

    /** Nearest Camera2 white-balance preset for a colour temperature. */
    private fun awbFor(kelvin: Int): Int = when {
        kelvin < 3500 -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
        kelvin < 4500 -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
        kelvin < 5800 -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
        kelvin < 6800 -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
        else -> CaptureRequest.CONTROL_AWB_MODE_SHADE
    }

    /** Tap to focus at a normalised viewfinder point; also moves the bokeh focus. */
    fun focusAt(x: Float, y: Float) {
        val cam = camera ?: return
        val point = previewView.meteringPointFactory.createPoint(x * previewView.width, y * previewView.height)
        cam.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
        depth?.focusX = x
        depth?.focusY = y
    }

    fun takePhoto() {
        val capture = imageCapture ?: return
        val state = lastState ?: return
        val clip = startLiveClip()
        capture.takePicture(io, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bitmap = try {
                    processPhoto(image, state)
                } finally {
                    image.close()
                }
                val jpeg = MediaSaver.encodeJpeg(bitmap)
                val thumb = Bitmap.createScaledBitmap(bitmap, 192, 192 * bitmap.height / bitmap.width, true)
                val finish = {
                    val uri = MediaSaver.savePhoto(context, jpeg, clip?.file)
                    main.execute {
                        vm.onCaptured(uri, thumb)
                        if (uri == null) vm.showMessage("Couldn't save the photo")
                    }
                }
                if (clip != null) clip.whenDone { io.execute(finish) } else finish()
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e(TAG, "Capture failed", exception)
                clip?.stop()
                main.execute { vm.showMessage("Capture failed") }
            }
        })
    }

    /** Rotates, mirrors, crops to the chosen ratio and watermarks a capture. */
    private fun processPhoto(image: ImageProxy, state: CameraUiState): Bitmap {
        var bitmap = image.toBitmap()
        val matrix = Matrix()
        matrix.postRotate(image.imageInfo.rotationDegrees.toFloat())
        if (state.lens == Lens.FRONT && state.mirrorFront) matrix.postScale(-1f, 1f)
        bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        val target = state.aspect.ratio
        val current = bitmap.width.toFloat() / bitmap.height
        if (kotlin.math.abs(current - target) > 0.02f) {
            bitmap = if (current > target) {
                val w = (bitmap.height * target).roundToInt()
                Bitmap.createBitmap(bitmap, (bitmap.width - w) / 2, 0, w, bitmap.height)
            } else {
                val h = (bitmap.width / target).roundToInt()
                Bitmap.createBitmap(bitmap, 0, (bitmap.height - h) / 2, bitmap.width, h)
            }
        }
        if (state.watermark) bitmap = MediaSaver.watermark(bitmap)
        return bitmap
    }

    /** A short clip recorded from the shutter press, turned into the Motion Photo video. */
    private inner class LiveClip(val file: File, private val active: Recording) {
        private var done = false
        private val waiters = mutableListOf<() -> Unit>()

        fun finished() = synchronized(this) {
            done = true
            waiters.forEach { it() }
            waiters.clear()
        }

        fun whenDone(block: () -> Unit) = synchronized(this) { if (done) block() else waiters += block }

        fun stop() = active.stop()
    }

    @SuppressLint("MissingPermission")
    private fun startLiveClip(): LiveClip? {
        val live = liveCapture ?: return null
        val file = File(context.cacheDir, "live_${System.nanoTime()}.mp4")
        var clip: LiveClip? = null
        val rec = live.output.prepareRecording(context, FileOutputOptions.Builder(file).build())
            .start(main) { event ->
                if (event is VideoRecordEvent.Finalize) clip?.finished()
            }
        clip = LiveClip(file, rec)
        previewView.postDelayed({ rec.stop() }, LIVE_CLIP_MS)
        return clip
    }

    fun startRecording() {
        val vc = videoCapture ?: return
        if (recording != null) return
        val name = MediaSaver.fileName("GLASS_VID")
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, "$name.mp4")
            put(android.provider.MediaStore.Video.Media.RELATIVE_PATH, MediaSaver.ALBUM)
        }
        val output = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        ).setContentValues(values).build()
        var pending = vc.output.prepareRecording(context, output)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            pending = pending.withAudioEnabled()
        }
        recording = pending.start(main) { event ->
            when (event) {
                is VideoRecordEvent.Start -> vm.onRecording(true)
                is VideoRecordEvent.Finalize -> {
                    recording = null
                    vm.onRecording(false)
                    if (event.hasError()) {
                        vm.showMessage("Recording failed (${event.error})")
                    } else {
                        val uri = event.outputResults.outputUri
                        io.execute {
                            val thumb = try {
                                context.contentResolver.loadThumbnail(uri, android.util.Size(192, 192), null)
                            } catch (e: Exception) {
                                null
                            }
                            main.execute { vm.onCaptured(uri, thumb) }
                        }
                    }
                    lastState?.let { apply(it) }
                }
            }
        }
    }

    fun stopRecording() {
        recording?.stop()
    }

    fun release() {
        recording?.stop()
        provider?.unbindAll()
        processor.release()
        depth?.close()
        io.shutdown()
    }

    companion object {
        private const val TAG = "CameraController"
        private const val LIVE_CLIP_MS = 1500L

        fun VideoResolution.quality(): Quality = when (this) {
            VideoResolution.R720 -> Quality.HD
            VideoResolution.HD -> Quality.FHD
            VideoResolution.R2K -> Quality.QHD
            VideoResolution.R4K -> Quality.UHD
        }

        /** Imported LUTs live in the app's files dir under their display name. */
        fun lutFile(context: Context, name: String) = File(File(context.filesDir, "luts"), "$name.cube")

        fun loadLut(context: Context, name: String): CubeLut? = try {
            CubeLut.parse(lutFile(context, name).readText())
        } catch (e: Exception) {
            Log.w(TAG, "Can't load LUT $name", e)
            null
        }
    }
}

/** Awaits a Guava future without the coroutines-guava artifact. */
suspend fun <T> ListenableFuture<T>.await(): T = suspendCancellableCoroutine { cont ->
    addListener({
        try {
            cont.resume(get())
        } catch (e: Exception) {
            cont.resumeWithException(e.cause ?: e)
        }
    }, Runnable::run)
}
