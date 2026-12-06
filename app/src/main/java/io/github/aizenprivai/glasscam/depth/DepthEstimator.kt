package io.github.aizenprivai.glasscam.depth

import android.content.Context
import android.util.Log
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import io.github.aizenprivai.glasscam.camera.DepthFrame
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Relative depth from one RGB frame with Depth Anything v2 Small (LiteRT export from
 * litert-community, Apache-2.0, dynamic INT8 weights). The model is bundled in the APK's
 * assets by the build; when it is missing, [isAvailable] is false and portrait mode keeps
 * its controls but cannot blur.
 *
 * The model runs on the GPU when it can (LiteRT CompiledModel with the OpenCL/OpenGL
 * accelerator: Mali-G720 on a Xiaomi 15T), otherwise on 4 CPU threads. The model loads on the
 * worker thread, which a GPU model must also run on; [onReady] reports the result.
 *
 * Frames arrive from the GL thread; inference runs on its own thread and frames that come in
 * while it is busy are dropped, so the camera never waits for the model.
 */
class DepthEstimator(
    context: Context,
    private val onReady: (available: Boolean, accelerator: String?) -> Unit,
    private val onDepth: (DepthFrame) -> Unit,
) {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "GlassCamDepth") }
    private val busy = AtomicBoolean(true) // until the model is loaded
    private var interpreter: Interpreter? = null
    private var gpuModel: CompiledModel? = null
    private var gpuInputs: List<TensorBuffer> = emptyList()
    private var gpuOutputs: List<TensorBuffer> = emptyList()

    /** Focus point in normalised upright-frame coordinates (0..1, origin top-left). */
    @Volatile var focusX = 0.5f

    @Volatile var focusY = 0.5f

    /** "GPU" or "CPU" once loaded; null while loading or when the model is missing. */
    @Volatile var accelerator: String? = null
        private set

    init {
        val app = context.applicationContext
        worker.execute {
            accelerator = loadGpu(app) ?: loadCpu(app)
            onReady(accelerator != null, accelerator)
            busy.set(false)
        }
    }

    /**
     * Compiles the model for the GPU. A native crash while compiling would kill the app, so a
     * flag is set during the attempt: if it is still set at the next launch, the GPU is skipped.
     */
    private fun loadGpu(context: Context): String? {
        val prefs = context.getSharedPreferences("depth_gpu", Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_GPU_ATTEMPT, false) || prefs.getBoolean(KEY_GPU_BROKEN, false)) {
            prefs.edit().putBoolean(KEY_GPU_ATTEMPT, false).putBoolean(KEY_GPU_BROKEN, true).commit()
            return null
        }
        prefs.edit().putBoolean(KEY_GPU_ATTEMPT, true).commit()
        return try {
            val model = CompiledModel.create(context.assets, MODEL_ASSET, CompiledModel.Options(Accelerator.GPU))
            gpuInputs = model.createInputBuffers()
            gpuOutputs = model.createOutputBuffers()
            gpuModel = model
            "GPU"
        } catch (e: Throwable) {
            Log.w(TAG, "GPU depth model unavailable, using the CPU", e)
            null
        } finally {
            prefs.edit().putBoolean(KEY_GPU_ATTEMPT, false).commit()
        }
    }

    private fun loadCpu(context: Context): String? = try {
        interpreter = Interpreter(loadModel(context), Interpreter.Options().setNumThreads(4))
        "CPU"
    } catch (e: Exception) {
        Log.w(TAG, "Depth model unavailable", e)
        null
    }

    /** Called from the GL thread with an RGBA frame (bottom row first) of the model's size. */
    fun submit(rgba: ByteBuffer, width: Int, height: Int, oesToDepth: FloatArray) {
        if (accelerator == null) return
        if (!busy.compareAndSet(false, true)) return
        val pixels = ByteArray(width * height * 4)
        rgba.get(pixels)
        worker.execute {
            try {
                onDepth(run(pixels, width, height, oesToDepth))
            } catch (e: Exception) {
                Log.e(TAG, "Depth inference failed", e)
            } finally {
                busy.set(false)
            }
        }
    }

    private fun run(rgba: ByteArray, w: Int, h: Int, oesToDepth: FloatArray): DepthFrame {
        val plane = w * h
        val floats = java.nio.FloatBuffer.wrap(FloatArray(plane * 3))
        // NCHW, rows top to bottom (glReadPixels gives bottom first), ImageNet normalisation.
        for (c in 0 until 3) {
            val mean = MEAN[c]
            val std = STD[c]
            for (y in 0 until h) {
                val src = (h - 1 - y) * w
                for (x in 0 until w) {
                    val v = (rgba[(src + x) * 4 + c].toInt() and 0xFF) / 255f
                    floats.put(c * plane + y * w + x, (v - mean) / std)
                }
            }
        }
        val depth = infer(floats.array(), plane)
        var min = Float.MAX_VALUE
        var max = -Float.MAX_VALUE
        for (i in 0 until plane) {
            val d = depth.get(i)
            if (d < min) min = d
            if (d > max) max = d
        }
        val range = (max - min).takeIf { it > 1e-6f } ?: 1f
        // Store bottom row first so the texture matches the FBO the frame was read from.
        val pixels = ByteArray(plane)
        for (y in 0 until h) {
            val dst = (h - 1 - y) * w
            for (x in 0 until w) {
                val n = (depth.get(y * w + x) - min) / range
                pixels[dst + x] = (n * 255f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return DepthFrame(w, h, pixels, focusValue(depth, w, h, min, range), oesToDepth)
    }

    /** Runs the model on NCHW floats; returns the [plane] relative-depth values. */
    private fun infer(input: FloatArray, plane: Int): java.nio.FloatBuffer {
        val gpu = gpuModel
        if (gpu != null) {
            gpuInputs[0].writeFloat(input)
            gpu.run(gpuInputs, gpuOutputs)
            return java.nio.FloatBuffer.wrap(gpuOutputs[0].readFloat())
        }
        val model = interpreter ?: error("No depth model")
        val inBuf = ByteBuffer.allocateDirect(input.size * 4).order(ByteOrder.nativeOrder())
        inBuf.asFloatBuffer().put(input)
        val output = ByteBuffer.allocateDirect(plane * 4).order(ByteOrder.nativeOrder())
        model.run(inBuf, output)
        output.rewind()
        return output.asFloatBuffer()
    }

    /** Mean normalised depth in a small window around the focus point (near = 1). */
    private fun focusValue(depth: java.nio.FloatBuffer, w: Int, h: Int, min: Float, range: Float): Float {
        val cx = (focusX * w).toInt()
        val cy = (focusY * h).toInt()
        val r = (w / 24).coerceAtLeast(2)
        var sum = 0f
        var n = 0
        for (y in (cy - r).coerceAtLeast(0) until (cy + r).coerceAtMost(h)) {
            for (x in (cx - r).coerceAtLeast(0) until (cx + r).coerceAtMost(w)) {
                sum += (depth.get(y * w + x) - min) / range
                n++
            }
        }
        return if (n == 0) 0.5f else sum / n
    }

    fun close() {
        worker.execute {
            interpreter?.close()
            interpreter = null
            gpuInputs.forEach { it.close() }
            gpuOutputs.forEach { it.close() }
            gpuModel?.close()
            gpuModel = null
        }
        worker.shutdown()
    }

    private fun loadModel(context: Context): MappedByteBuffer {
        context.assets.openFd(MODEL_ASSET).use { fd ->
            FileInputStream(fd.fileDescriptor).use { stream ->
                return stream.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            }
        }
    }

    companion object {
        private const val TAG = "DepthEstimator"
        const val MODEL_ASSET = "depth/depth_anything_v2_small_wi8_afp32.tflite"
        private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)
        private const val KEY_GPU_ATTEMPT = "attempt"
        private const val KEY_GPU_BROKEN = "broken"
    }
}
