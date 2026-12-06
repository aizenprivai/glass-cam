package io.github.aizenprivai.glasscam.depth

import android.content.Context
import android.util.Log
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
 * Frames arrive from the GL thread; inference runs on its own thread and frames that come in
 * while it is busy are dropped, so the camera never waits for the model.
 */
class DepthEstimator(context: Context, private val onDepth: (DepthFrame) -> Unit) {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "GlassCamDepth") }
    private val busy = AtomicBoolean(false)
    private var interpreter: Interpreter? = null

    /** Focus point in normalised upright-frame coordinates (0..1, origin top-left). */
    @Volatile var focusX = 0.5f

    @Volatile var focusY = 0.5f

    val isAvailable: Boolean

    init {
        isAvailable = try {
            interpreter = Interpreter(loadModel(context), Interpreter.Options().setNumThreads(4))
            true
        } catch (e: Exception) {
            Log.w(TAG, "Depth model unavailable", e)
            false
        }
    }

    /** Called from the GL thread with an RGBA frame (bottom row first) of the model's size. */
    fun submit(rgba: ByteBuffer, width: Int, height: Int, oesToDepth: FloatArray) {
        val model = interpreter ?: return
        if (!busy.compareAndSet(false, true)) return
        val pixels = ByteArray(width * height * 4)
        rgba.get(pixels)
        worker.execute {
            try {
                onDepth(run(model, pixels, width, height, oesToDepth))
            } catch (e: Exception) {
                Log.e(TAG, "Depth inference failed", e)
            } finally {
                busy.set(false)
            }
        }
    }

    private fun run(model: Interpreter, rgba: ByteArray, w: Int, h: Int, oesToDepth: FloatArray): DepthFrame {
        val plane = w * h
        val input = ByteBuffer.allocateDirect(plane * 3 * 4).order(ByteOrder.nativeOrder())
        val floats = input.asFloatBuffer()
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
        val output = ByteBuffer.allocateDirect(plane * 4).order(ByteOrder.nativeOrder())
        model.run(input, output)
        output.rewind()
        val depth = output.asFloatBuffer()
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
    }
}
