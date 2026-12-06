package io.github.aizenprivai.glasscam.model

/*
 * Pure state transitions of the camera screen, kept out of the ViewModel so they can be
 * unit-tested without Android.
 */

/** A tap on a tile of the quick tools grid. */
fun CameraUiState.onTool(tool: Tool): CameraUiState = when (tool) {
    Tool.FLASH -> copy(flash = FlashMode.entries[(flash.ordinal + 1) % FlashMode.entries.size])
    Tool.LIVE -> if (mode == CaptureMode.NIGHT) copy(message = "Live is off in Night mode") else copy(live = !live)
    Tool.ASPECT -> copy(aspect = nextAspect())
    Tool.HDR -> if (hdrAvailable) copy(hdr = !hdr) else copy(message = "HDR is not available on this camera")
    Tool.EXPOSURE -> copy(panel = Panel.EXPOSURE)
    Tool.GUIDES -> copy(guides = !guides)
    Tool.TIMER -> copy(timer = timer.next())
    Tool.FILTER -> copy(panel = Panel.FILTERS)
    Tool.GLASS -> copy(panel = Panel.GLASS)
    Tool.TOOLS -> copy(panel = Panel.SETTINGS)
    Tool.WATERMARK -> copy(watermark = !watermark)
    Tool.ABOUT -> copy(panel = Panel.ABOUT)
}

/** A tap on an item of the top bar. */
fun CameraUiState.onTopItem(item: TopItem): CameraUiState = when (item) {
    TopItem.FLASH -> onTool(Tool.FLASH)
    TopItem.LIVE -> onTool(Tool.LIVE)
    TopItem.TIMER -> onTool(Tool.TIMER)
    TopItem.NIGHT -> if (nightAvailable) copy(night = !night) else copy(message = "Night mode is not available")
    TopItem.ASPECT -> onTool(Tool.ASPECT)
    TopItem.FILTER -> copy(panel = if (panel == Panel.FILTERS) Panel.NONE else Panel.FILTERS)
    TopItem.LUT -> if (lutName == null) copy(panel = Panel.FORMAT) else copy(lutEnabled = !lutEnabled)
    TopItem.HDR -> onTool(Tool.HDR)
    TopItem.GUIDES -> onTool(Tool.GUIDES)
    TopItem.EXPOSURE -> copy(panel = if (panel == Panel.EXPOSURE) Panel.NONE else Panel.EXPOSURE)
    TopItem.STABILIZATION -> copy(stabilization = !stabilization)
    TopItem.VIDEO_FORMAT -> copy(panel = if (panel == Panel.FORMAT) Panel.NONE else Panel.FORMAT)
    TopItem.LOG -> copy(fakeLog = !fakeLog)
}

/** Video only offers the two recording frames; photo cycles through all three ratios. */
private fun CameraUiState.nextAspect(): AspectRatio = if (mode.isVideo) {
    if (aspect == AspectRatio.NINE_SIXTEEN) AspectRatio.THREE_FOUR else AspectRatio.NINE_SIXTEEN
} else {
    aspect.next()
}

/** Switches capture mode; ignored while recording. */
fun CameraUiState.withMode(next: CaptureMode): CameraUiState {
    if (recording || next == mode) return this
    val nextAspect = if (next.isVideo && aspect == AspectRatio.SQUARE) AspectRatio.NINE_SIXTEEN else aspect
    return copy(
        mode = next,
        aspect = nextAspect,
        switching = true,
        panel = Panel.NONE,
        zoomWheelOpen = false,
        countdown = null,
        showDepthMap = showDepthMap && next.hasDepth,
    )
}

/** "Edit": pins or unpins a top bar shortcut (at least one, at most [MAX_SHORTCUTS]). */
fun CameraUiState.togglePinned(item: TopItem): CameraUiState = when {
    item in photoShortcuts && photoShortcuts.size > 1 -> copy(photoShortcuts = photoShortcuts - item)
    item in photoShortcuts -> this
    photoShortcuts.size < MAX_SHORTCUTS -> copy(photoShortcuts = photoShortcuts + item)
    else -> copy(message = "The top bar holds $MAX_SHORTCUTS shortcuts")
}

/** Picks a resolution the camera supports; the format panel greys out the others. */
fun CameraUiState.withResolution(r: VideoResolution): CameraUiState =
    if (r in supportedResolutions) copy(resolution = r) else copy(message = "${r.label} is not supported")

fun CameraUiState.withFrameRate(f: FrameRate): CameraUiState =
    if (f in supportedFrameRates) copy(frameRate = f) else copy(message = "${f.fps} fps is not supported")

/** The tool tile that corresponds to a pinnable top bar item, for the "Edit" mode badges. */
fun TopItem.tool(): Tool? = when (this) {
    TopItem.FLASH -> Tool.FLASH
    TopItem.LIVE -> Tool.LIVE
    TopItem.TIMER -> Tool.TIMER
    TopItem.ASPECT -> Tool.ASPECT
    TopItem.FILTER -> Tool.FILTER
    TopItem.HDR -> Tool.HDR
    TopItem.GUIDES -> Tool.GUIDES
    TopItem.EXPOSURE -> Tool.EXPOSURE
    else -> null
}

fun Tool.topItem(): TopItem? = TopItem.entries.firstOrNull { it.tool() == this }
