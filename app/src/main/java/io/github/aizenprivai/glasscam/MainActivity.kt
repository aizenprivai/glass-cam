package io.github.aizenprivai.glasscam

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.aizenprivai.glasscam.camera.CameraController
import io.github.aizenprivai.glasscam.camera.MediaSaver
import io.github.aizenprivai.glasscam.model.CubeLut
import io.github.aizenprivai.glasscam.ui.CameraScreen
import io.github.aizenprivai.glasscam.ui.controls.plainClickable
import io.github.aizenprivai.glasscam.ui.glass.Glass
import io.github.aizenprivai.glasscam.ui.glass.glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val vm: CameraViewModel by viewModels()

    private val lutPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importLut(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestHighRefreshRate()
        // A camera shouldn't let the screen sleep while you frame a shot or film.
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        vm.onAddLut = { lutPicker.launch(arrayOf("*/*")) }
        vm.onOpenGallery = ::openGallery
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        setContent {
            val context = LocalContext.current
            var granted by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED,
                )
            }
            val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                granted = it[Manifest.permission.CAMERA] == true
            }
            LaunchedEffect(Unit) {
                if (!granted) launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
            }
            if (granted) {
                CameraHost(vm, version)
            } else {
                PermissionScreen {
                    launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                }
            }
        }
    }

    /**
     * Runs the interface at the screen's highest refresh rate (120 Hz on a Xiaomi 15T): the
     * liquid lens, springs and zoom wheel follow the finger more closely.
     */
    private fun requestHighRefreshRate() {
        val display = display ?: return
        val current = display.mode
        val best = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }

    /** Volume keys act as the shutter (photo, or start/stop recording), like the system camera. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        val volume = keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
        val cameraAllowed = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (volume && vm.state.value.volumeShutter && cameraAllowed) {
            if (event.repeatCount == 0) vm.shutter()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun openGallery(uri: Uri?) {
        val intent = if (uri != null) {
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, contentResolver.getType(uri))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else {
            Intent(Intent.ACTION_VIEW).setType("image/*")
        }
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            vm.showMessage("No gallery app")
        }
    }

    /** Validates a picked .cube file and keeps a copy in the app's storage. */
    private fun importLut(uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = displayName(uri)?.substringBeforeLast('.')
                        ?.replace(Regex("[^A-Za-z0-9 _.-]"), "")?.trim()?.ifEmpty { null } ?: "LUT"
                    val size = contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1
                    require(size < MAX_LUT_BYTES) { "LUT file is too large" }
                    val text = contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                        ?: error("Can't read the file")
                    CubeLut.parse(text)
                    val file = CameraController.lutFile(this@MainActivity, name)
                    file.parentFile?.mkdirs()
                    file.writeText(text)
                    name
                }
            }
            result.fold(
                onSuccess = vm::onLutImported,
                onFailure = { vm.showMessage("Invalid LUT: ${it.message}") },
            )
        }
    }

    private fun displayName(uri: Uri): String? =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    companion object {
        private const val MAX_LUT_BYTES = 20L * 1024 * 1024
    }
}

/** Binds the camera to the screen. */
@Composable
private fun CameraHost(vm: CameraViewModel, version: String) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val state by vm.state.collectAsStateWithLifecycle()
    val thumbnail by vm.thumbnail.collectAsStateWithLifecycle()
    val previewView = remember {
        PreviewView(context).apply {
            // TextureView mode: its frames can be recorded for the glass backdrop.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val controller = remember { CameraController(context, owner, previewView, vm) }
    LaunchedEffect(controller) {
        vm.onFocus = controller::focusAt
        controller.start()
    }
    LaunchedEffect(state) { controller.apply(state) }
    LaunchedEffect(controller) {
        vm.commands.collect { command ->
            when (command) {
                CameraCommand.TakePhoto -> controller.takePhoto()
                CameraCommand.StartRecording -> controller.startRecording()
                CameraCommand.StopRecording -> controller.stopRecording()
            }
        }
    }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { MediaSaver.latest(context) }?.let { (uri, bitmap) -> vm.onCaptured(uri, bitmap) }
    }
    DisposableEffect(controller) { onDispose { controller.release() } }

    CameraScreen(state, thumbnail?.asImageBitmap(), vm, version) { modifier ->
        AndroidView({ previewView }, modifier)
    }
}

@Composable
private fun PermissionScreen(onRequest: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(
                "Glass Cam needs the camera.\nThe microphone is only used to record sound in videos.",
                style = TextStyle(color = Color.White, fontSize = 16.sp, textAlign = TextAlign.Center, lineHeight = 22.sp),
                modifier = Modifier.padding(horizontal = 32.dp),
            )
            Box(
                Modifier
                    .glass(RoundedCornerShape(50), accent = Glass.Accent)
                    .plainClickable(onClick = onRequest)
                    .padding(horizontal = 26.dp, vertical = 12.dp),
            ) {
                Text("Allow camera", style = TextStyle(color = Glass.Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold))
            }
        }
    }
}
