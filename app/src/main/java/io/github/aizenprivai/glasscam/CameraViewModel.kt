package io.github.aizenprivai.glasscam

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.CaptureMode
import io.github.aizenprivai.glasscam.model.Filter
import io.github.aizenprivai.glasscam.model.FrameRate
import io.github.aizenprivai.glasscam.model.GlassSettings
import io.github.aizenprivai.glasscam.model.Lens
import io.github.aizenprivai.glasscam.model.Panel
import io.github.aizenprivai.glasscam.model.ProSettings
import io.github.aizenprivai.glasscam.model.Tool
import io.github.aizenprivai.glasscam.model.TopItem
import io.github.aizenprivai.glasscam.model.VideoResolution
import io.github.aizenprivai.glasscam.model.onTool
import io.github.aizenprivai.glasscam.model.onTopItem
import io.github.aizenprivai.glasscam.model.togglePinned
import io.github.aizenprivai.glasscam.model.topItem
import io.github.aizenprivai.glasscam.model.withFrameRate
import io.github.aizenprivai.glasscam.model.withMode
import io.github.aizenprivai.glasscam.model.withResolution
import io.github.aizenprivai.glasscam.settings.SettingsStore
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One-off requests from the UI to the camera. */
sealed interface CameraCommand {
    data object TakePhoto : CameraCommand
    data object StartRecording : CameraCommand
    data object StopRecording : CameraCommand
}

/** Everything the camera screen can ask for. A no-op implementation backs previews and tests. */
interface CameraActions {
    fun selectMode(mode: CaptureMode) {}
    fun setZoom(zoom: Float) {}
    fun setZoomWheel(open: Boolean) {}
    fun shutter() {}
    fun tool(tool: Tool) {}
    fun topItem(item: TopItem) {}
    fun openPanel(panel: Panel) {}
    fun closePanel() {}
    fun setResolution(resolution: VideoResolution) {}
    fun setFrameRate(frameRate: FrameRate) {}
    fun setLutEnabled(enabled: Boolean) {}
    fun addLut() {}
    fun setFakeLog(enabled: Boolean) {}
    fun setHdrVideo(enabled: Boolean) {}
    fun setLevel(enabled: Boolean) {}
    fun setVolumeShutter(enabled: Boolean) {}
    fun setZebra(enabled: Boolean) {}
    fun setPeaking(enabled: Boolean) {}
    fun setAperture(f: Float) {}
    fun toggleAiDepth() {}
    fun toggleDepthMap() {}
    fun switchLens() {}
    fun openGallery() {}
    fun setExposure(ev: Float) {}
    fun setFilter(filter: Filter) {}
    fun setGlass(glass: GlassSettings) {}
    fun setHaptics(enabled: Boolean) {}
    fun setMirrorFront(enabled: Boolean) {}
    fun toggleEditShortcuts() {}
    fun togglePinned(item: TopItem) {}
    fun setPro(pro: ProSettings) {}
    fun focusAt(x: Float, y: Float) {}
    fun dismissMessage() {}
}

/** Holds the screen state, persists settings and turns UI actions into camera commands. */
@OptIn(FlowPreview::class)
class CameraViewModel(app: Application) : AndroidViewModel(app), CameraActions {
    private val store = SettingsStore(app)
    private val _state = MutableStateFlow(CameraUiState())
    val state: StateFlow<CameraUiState> = _state

    private val _commands = Channel<CameraCommand>(Channel.BUFFERED)
    val commands = _commands.receiveAsFlow()

    /** Set by the activity: opens the system picker for a .cube file. */
    var onAddLut: () -> Unit = {}

    /** Set by the activity: opens the latest capture. */
    var onOpenGallery: (Uri?) -> Unit = {}

    /** Set by the activity: focus/metering at a normalised viewfinder point. */
    var onFocus: (Float, Float) -> Unit = { _, _ -> }

    var lastCapture: Uri? = null
        private set

    private val _thumbnail = MutableStateFlow<Bitmap?>(null)
    val thumbnail: StateFlow<Bitmap?> = _thumbnail

    private var countdownJob: Job? = null
    private var recordingJob: Job? = null

    init {
        viewModelScope.launch {
            _state.value = store.load(_state.value)
            _state.drop(1)
                .map { it.copy(message = null, switching = false, recordingSeconds = 0, countdown = null) }
                .distinctUntilChanged()
                .debounce(400)
                .collect { store.save(it) }
        }
    }

    private fun update(block: (CameraUiState) -> CameraUiState) = _state.update(block)

    override fun selectMode(mode: CaptureMode) {
        countdownJob?.cancel()
        update { it.withMode(mode) }
        clearSwitchingLater()
    }

    /** Safety net: the viewfinder never stays blurred if the camera doesn't report back. */
    private fun clearSwitchingLater() {
        viewModelScope.launch {
            delay(1500)
            update { it.copy(switching = false) }
        }
    }

    override fun setZoom(zoom: Float) = update { it.copy(zoom = zoom.coerceIn(it.minZoom, it.maxZoom)) }

    override fun setZoomWheel(open: Boolean) = update { it.copy(zoomWheelOpen = open) }

    override fun shutter() {
        val s = _state.value
        if (s.mode.isVideo) {
            _commands.trySend(if (s.recording) CameraCommand.StopRecording else CameraCommand.StartRecording)
            return
        }
        if (countdownJob?.isActive == true) {
            countdownJob?.cancel()
            update { it.copy(countdown = null) }
            return
        }
        if (s.timer.seconds == 0) {
            _commands.trySend(CameraCommand.TakePhoto)
            return
        }
        countdownJob = viewModelScope.launch {
            for (n in s.timer.seconds downTo 1) {
                update { it.copy(countdown = n) }
                delay(1000)
            }
            update { it.copy(countdown = null) }
            _commands.send(CameraCommand.TakePhoto)
        }
    }

    override fun tool(tool: Tool) {
        val s = _state.value
        if (s.editingShortcuts) {
            val item = tool.topItem()
            if (item != null) {
                update { it.togglePinned(item) }
            } else {
                update { it.copy(message = "${tool.label} can't be pinned") }
            }
            return
        }
        update { it.onTool(tool) }
    }

    override fun topItem(item: TopItem) = update { it.onTopItem(item) }
    override fun openPanel(panel: Panel) = update { it.copy(panel = panel, zoomWheelOpen = false) }
    override fun closePanel() = update { it.copy(panel = Panel.NONE, editingShortcuts = false) }
    override fun setResolution(resolution: VideoResolution) = update { it.withResolution(resolution) }
    override fun setFrameRate(frameRate: FrameRate) = update { it.withFrameRate(frameRate) }
    override fun setLutEnabled(enabled: Boolean) = update { it.copy(lutEnabled = enabled && it.lutName != null) }
    override fun addLut() = onAddLut()
    override fun setFakeLog(enabled: Boolean) = update { it.copy(fakeLog = enabled) }
    override fun setHdrVideo(enabled: Boolean) = update {
        when {
            it.recording -> it
            enabled && !it.hdrVideoAvailable -> it.copy(message = "HDR video isn't available on this camera")
            else -> it.copy(hdrVideo = enabled)
        }
    }
    override fun setLevel(enabled: Boolean) = update { it.copy(level = enabled) }
    override fun setVolumeShutter(enabled: Boolean) = update { it.copy(volumeShutter = enabled) }
    override fun setZebra(enabled: Boolean) = update { it.copy(zebra = enabled) }
    override fun setPeaking(enabled: Boolean) = update { it.copy(peaking = enabled) }
    override fun setAperture(f: Float) = update { it.copy(aperture = f) }
    override fun toggleAiDepth() = update {
        if (it.depthAvailable) it.copy(aiDepth = !it.aiDepth) else it.copy(message = "Depth model not installed")
    }
    override fun toggleDepthMap() = update { it.copy(showDepthMap = !it.showDepthMap) }
    override fun switchLens() {
        update { if (it.recording) it else it.copy(lens = if (it.lens == Lens.BACK) Lens.FRONT else Lens.BACK, switching = true) }
        clearSwitchingLater()
    }
    override fun openGallery() = onOpenGallery(lastCapture)
    override fun setExposure(ev: Float) = update { it.copy(exposureEv = ev) }
    override fun setFilter(filter: Filter) = update { it.copy(filter = filter) }
    override fun setGlass(glass: GlassSettings) = update { it.copy(glass = glass) }
    override fun setHaptics(enabled: Boolean) = update { it.copy(haptics = enabled) }
    override fun setMirrorFront(enabled: Boolean) = update { it.copy(mirrorFront = enabled) }
    override fun toggleEditShortcuts() = update { it.copy(editingShortcuts = !it.editingShortcuts) }
    override fun togglePinned(item: TopItem) = update { it.togglePinned(item) }
    override fun setPro(pro: ProSettings) = update { it.copy(pro = pro) }
    override fun focusAt(x: Float, y: Float) = onFocus(x, y)
    override fun dismissMessage() = update { it.copy(message = null) }

    // ---- Reports from the camera controller ----

    fun onCameraReady(
        minZoom: Float,
        maxZoom: Float,
        baseFocalMm: Float,
        resolutions: Set<VideoResolution>,
        /** Null in photo modes: keeps what the last video session reported. */
        frameRates: Set<FrameRate>?,
        hdrAvailable: Boolean,
        nightAvailable: Boolean,
        hdrVideoAvailable: Boolean,
    ) = update { s ->
        s.copy(
            minZoom = minZoom,
            maxZoom = maxZoom,
            baseFocalMm = baseFocalMm,
            zoom = s.zoom.coerceIn(minZoom, maxZoom),
            supportedResolutions = resolutions.ifEmpty { VideoResolution.entries.toSet() },
            supportedFrameRates = frameRates?.ifEmpty { setOf(FrameRate.FPS30) } ?: s.supportedFrameRates,
            resolution = if (resolutions.isEmpty() || s.resolution in resolutions) s.resolution else resolutions.max(),
            frameRate = if (frameRates.isNullOrEmpty() || s.frameRate in frameRates) s.frameRate else frameRates.max(),
            hdrAvailable = hdrAvailable,
            nightAvailable = nightAvailable,
            hdr = s.hdr && hdrAvailable,
            hdrVideoAvailable = hdrVideoAvailable,
            switching = false,
        )
    }

    fun onDepthModel(available: Boolean, accelerator: String?) = update {
        it.copy(depthAvailable = available, aiDepth = it.aiDepth && available, depthAccelerator = accelerator)
    }

    fun onSwitchDone() = update { it.copy(switching = false) }

    fun onCaptured(uri: Uri?, thumbnail: Bitmap?) {
        if (uri != null) lastCapture = uri
        if (thumbnail != null) _thumbnail.value = thumbnail
    }

    fun onLutImported(name: String) = update { it.copy(lutName = name, lutEnabled = true) }

    fun onRecording(active: Boolean) {
        recordingJob?.cancel()
        update { it.copy(recording = active, recordingSeconds = 0) }
        if (active) {
            recordingJob = viewModelScope.launch {
                while (true) {
                    delay(1000)
                    update { it.copy(recordingSeconds = it.recordingSeconds + 1) }
                }
            }
        }
    }

    fun showMessage(text: String) = update { it.copy(message = text) }
}
