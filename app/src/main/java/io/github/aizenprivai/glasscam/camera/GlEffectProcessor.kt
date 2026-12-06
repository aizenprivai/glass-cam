package io.github.aizenprivai.glasscam.camera

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import androidx.core.util.Consumer
import io.github.aizenprivai.glasscam.model.CubeLut
import io.github.aizenprivai.glasscam.model.FakeLog
import io.github.aizenprivai.glasscam.model.Filter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executor

/**
 * Everything the GL effect needs to know about the look, set from the UI thread.
 * [blur] is the bokeh strength (0 = off); [focusDepth] is the relative depth kept sharp.
 */
data class EffectParams(
    val filter: Filter = Filter.NONE,
    val lutEnabled: Boolean = false,
    val fakeLog: Boolean = false,
    val blur: Float = 0f,
    val showDepthMap: Boolean = false,
    /** Viewfinder aids, never recorded: zebra stripes on clipped highlights and focus peaking. */
    val zebra: Boolean = false,
    val peaking: Boolean = false,
)

/** A depth map in the coordinates of the frame it was estimated from. */
class DepthFrame(val width: Int, val height: Int, val pixels: ByteArray, val focus: Float, val oesToDepth: FloatArray)

/** Receives small RGBA frames (row 0 at the bottom, as glReadPixels returns them) for depth estimation. */
fun interface DepthInputListener {
    fun onFrame(rgba: ByteBuffer, width: Int, height: Int, oesToDepth: FloatArray)
}

/**
 * CameraX [SurfaceProcessor] that runs one fragment shader over every camera frame and draws
 * the result to each output (preview, video recording and still capture), so the viewfinder,
 * the recording and the photo look the same.
 *
 * The shader applies, in order: depth-driven bokeh (portrait and cinematic), the colour filter,
 * the fake log curve and the user's 3D LUT. It also feeds downscaled frames to the depth model.
 * All GL work happens on one dedicated thread.
 */
class GlEffectProcessor : SurfaceProcessor {
    private val thread = HandlerThread("GlassCamGL").apply { start() }
    private val handler = Handler(thread.looper)

    /** Runs tasks on the GL thread. */
    val executor: Executor = Executor { handler.post(it) }

    @Volatile var params: EffectParams = EffectParams()

    /** Set to receive frames for depth estimation; `null` turns the depth pass off. */
    @Volatile var depthListener: DepthInputListener? = null

    /** Minimum time between two frames sent to [depthListener]. */
    @Volatile var depthIntervalMs: Long = 350

    /** Rotation (degrees) that makes the camera buffer upright, for the depth model. */
    @Volatile var uprightRotation: Int = 90

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var pbuffer: EGLSurface = EGL14.EGL_NO_SURFACE

    private var mainProgram = 0
    private var copyProgram = 0
    private var oesTexture = 0
    private var lutTexture = 0
    private var depthTexture = 0
    private var depthFbo = 0
    private var depthFboTexture = 0
    private var lutSize = 0
    private var depthReady = false
    private var depthFocus = 0.5f
    private val oesToDepth = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

    private var surfaceTexture: SurfaceTexture? = null
    private var inputSize = Size(1920, 1080)
    private val outputs = LinkedHashMap<SurfaceOutput, EGLSurface>()
    private var lastDepthFrame = 0L
    private var released = false

    private val stMatrix = FloatArray(16)
    private val outMatrix = FloatArray(16)

    private val quad: FloatBuffer = floatBuffer(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    private val quadTex: FloatBuffer = floatBuffer(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)

    /** Uploads a new LUT, or removes it with `null`. */
    fun setLut(lut: CubeLut?) {
        handler.post {
            if (released || !ensureEgl()) return@post
            if (lut == null) {
                lutSize = 0
                return@post
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTexture)
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage3D(
                GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGB16F, lut.size, lut.size, lut.size, 0,
                GLES30.GL_RGB, GLES30.GL_FLOAT, floatBuffer(*lut.data),
            )
            lutSize = lut.size
        }
    }

    /** Uploads the latest depth map. */
    fun setDepth(frame: DepthFrame?) {
        handler.post {
            if (released || !ensureEgl()) return@post
            if (frame == null) {
                depthReady = false
                return@post
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexture)
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R8, frame.width, frame.height, 0,
                GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, ByteBuffer.wrap(frame.pixels),
            )
            frame.oesToDepth.copyInto(oesToDepth)
            depthFocus = frame.focus
            depthReady = true
        }
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (released || !ensureEgl()) {
            request.willNotProvideSurface()
            return
        }
        val st = SurfaceTexture(oesTexture)
        st.setDefaultBufferSize(request.resolution.width, request.resolution.height)
        val surface = Surface(st)
        inputSize = request.resolution
        st.setOnFrameAvailableListener({ drawFrame(it) }, handler)
        surfaceTexture = st
        request.provideSurface(surface, executor) {
            st.setOnFrameAvailableListener(null)
            st.release()
            surface.release()
            if (surfaceTexture === st) surfaceTexture = null
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        if (released || !ensureEgl()) {
            surfaceOutput.close()
            return
        }
        val surface = surfaceOutput.getSurface(executor, Consumer {
            outputs.remove(surfaceOutput)?.let { EGL14.eglDestroySurface(display, it) }
            surfaceOutput.close()
        })
        val egl = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        if (egl == EGL14.EGL_NO_SURFACE) {
            Log.e(TAG, "eglCreateWindowSurface failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
            surfaceOutput.close()
            return
        }
        outputs[surfaceOutput] = egl
    }

    /** Frees GL resources and stops the thread. */
    fun release() {
        handler.post {
            released = true
            outputs.forEach { (out, egl) ->
                EGL14.eglDestroySurface(display, egl)
                out.close()
            }
            outputs.clear()
            surfaceTexture?.release()
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroySurface(display, pbuffer)
                EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
            thread.quitSafely()
        }
    }

    private fun drawFrame(st: SurfaceTexture) {
        if (released || st !== surfaceTexture) return
        EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)
        st.updateTexImage()
        st.getTransformMatrix(stMatrix)
        val p = params
        for ((out, egl) in outputs) {
            if (!EGL14.eglMakeCurrent(display, egl, egl, context)) continue
            out.updateTransformMatrix(outMatrix, stMatrix)
            val previewOnly = out.targets and CameraEffect.PREVIEW != 0 &&
                out.targets and CameraEffect.VIDEO_CAPTURE == 0
            drawMain(outMatrix, out.size, p, previewOnly)
            EGLExt.eglPresentationTimeANDROID(display, egl, st.timestamp)
            EGL14.eglSwapBuffers(display, egl)
        }
        val listener = depthListener
        val now = SystemClock.elapsedRealtime()
        if (listener != null && now - lastDepthFrame >= depthIntervalMs) {
            lastDepthFrame = now
            EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)
            readDepthInput(listener)
        }
    }

    private fun drawMain(texMatrix: FloatArray, size: Size, p: EffectParams, previewOnly: Boolean) {
        val showDepth = previewOnly && p.showDepthMap
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, size.width, size.height)
        GLES30.glUseProgram(mainProgram)
        bindQuad(mainProgram, texMatrix)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexture)
        GLES30.glUniform1i(loc(mainProgram, "uCam"), 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTexture)
        GLES30.glUniform1i(loc(mainProgram, "uLut"), 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexture)
        GLES30.glUniform1i(loc(mainProgram, "uDepth"), 2)
        GLES30.glUniformMatrix4fv(loc(mainProgram, "uColor"), 1, true, p.filter.matrix, 0)
        GLES30.glUniform1i(loc(mainProgram, "uLutOn"), if (p.lutEnabled && lutSize > 0) 1 else 0)
        GLES30.glUniform1f(loc(mainProgram, "uLutSize"), lutSize.toFloat().coerceAtLeast(2f))
        GLES30.glUniform1i(loc(mainProgram, "uLogOn"), if (p.fakeLog) 1 else 0)
        GLES30.glUniform1f(loc(mainProgram, "uBlur"), if (depthReady) p.blur else 0f)
        GLES30.glUniform1f(loc(mainProgram, "uFocus"), depthFocus)
        GLES30.glUniformMatrix4fv(loc(mainProgram, "uDepthMatrix"), 1, false, oesToDepth, 0)
        GLES30.glUniform1f(loc(mainProgram, "uAspect"), inputSize.width.toFloat() / inputSize.height)
        GLES30.glUniform1i(loc(mainProgram, "uShowDepth"), if (showDepth && depthReady) 1 else 0)
        GLES30.glUniform1i(loc(mainProgram, "uZebra"), if (previewOnly && p.zebra) 1 else 0)
        GLES30.glUniform1i(loc(mainProgram, "uPeak"), if (previewOnly && p.peaking) 1 else 0)
        GLES30.glUniform2f(loc(mainProgram, "uTexel"), 1f / inputSize.width, 1f / inputSize.height)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    /** Renders the frame upright and stretched to the model's size, then reads it back. */
    private fun readDepthInput(listener: DepthInputListener) {
        val w = DEPTH_INPUT_WIDTH
        val h = DEPTH_INPUT_HEIGHT
        // A = stMatrix · R: maps FBO coordinates to camera-texture coordinates.
        val rotation = FloatArray(16)
        Matrix.setIdentityM(rotation, 0)
        Matrix.translateM(rotation, 0, 0.5f, 0.5f, 0f)
        Matrix.rotateM(rotation, 0, uprightRotation.toFloat(), 0f, 0f, 1f)
        Matrix.translateM(rotation, 0, -0.5f, -0.5f, 0f)
        val a = FloatArray(16)
        Matrix.multiplyMM(a, 0, stMatrix, 0, rotation, 0)
        val inverse = FloatArray(16)
        if (!Matrix.invertM(inverse, 0, a, 0)) return

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, depthFbo)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glUseProgram(copyProgram)
        bindQuad(copyProgram, a)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexture)
        GLES30.glUniform1i(loc(copyProgram, "uCam"), 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        val buffer = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buffer)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        buffer.rewind()
        listener.onFrame(buffer, w, h, inverse)
    }

    private fun bindQuad(program: Int, texMatrix: FloatArray) {
        val aPos = GLES30.glGetAttribLocation(program, "aPos")
        val aTex = GLES30.glGetAttribLocation(program, "aTex")
        GLES30.glEnableVertexAttribArray(aPos)
        GLES30.glVertexAttribPointer(aPos, 2, GLES30.GL_FLOAT, false, 0, quad)
        GLES30.glEnableVertexAttribArray(aTex)
        GLES30.glVertexAttribPointer(aTex, 2, GLES30.GL_FLOAT, false, 0, quadTex)
        GLES30.glUniformMatrix4fv(loc(program, "uTexMatrix"), 1, false, texMatrix, 0)
    }

    private val locations = HashMap<String, Int>()

    /** Uniform location, looked up once per program: frames run at up to 60 per second. */
    private fun loc(program: Int, name: String): Int =
        locations.getOrPut("$program/$name") { GLES30.glGetUniformLocation(program, name) }

    private fun ensureEgl(): Boolean {
        if (display != EGL14.EGL_NO_DISPLAY) return true
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            display = EGL14.EGL_NO_DISPLAY
            return false
        }
        val attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, count, 0)
        config = configs[0] ?: return false
        context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0,
        )
        pbuffer = EGL14.eglCreatePbufferSurface(
            display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
        )
        EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)

        mainProgram = program(VERTEX, MAIN_FRAGMENT)
        copyProgram = program(VERTEX, COPY_FRAGMENT)
        val tex = IntArray(4)
        GLES30.glGenTextures(4, tex, 0)
        oesTexture = tex[0]
        lutTexture = tex[1]
        depthTexture = tex[2]
        depthFboTexture = tex[3]
        setupTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexture)
        setupTexture(GLES30.GL_TEXTURE_3D, lutTexture)
        GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGB16F, 2, 2, 2, 0, GLES30.GL_RGB, GLES30.GL_FLOAT,
            floatBuffer(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 1f, 1f, 0f, 0f, 0f, 1f, 1f, 0f, 1f, 0f, 1f, 1f, 1f, 1f, 1f))
        setupTexture(GLES30.GL_TEXTURE_2D, depthTexture)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R8, 1, 1, 0, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE,
            ByteBuffer.wrap(byteArrayOf(0)))
        setupTexture(GLES30.GL_TEXTURE_2D, depthFboTexture)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, DEPTH_INPUT_WIDTH, DEPTH_INPUT_HEIGHT, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        val fbo = IntArray(1)
        GLES30.glGenFramebuffers(1, fbo, 0)
        depthFbo = fbo[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, depthFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D,
            depthFboTexture, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        return true
    }

    private fun setupTexture(target: Int, id: Int) {
        GLES30.glBindTexture(target, id)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        if (target == GLES30.GL_TEXTURE_3D) {
            GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
        }
    }

    private fun program(vertex: String, fragment: String): Int {
        fun shader(type: Int, source: String): Int {
            val id = GLES30.glCreateShader(type)
            GLES30.glShaderSource(id, source)
            GLES30.glCompileShader(id)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) Log.e(TAG, "Shader error: " + GLES30.glGetShaderInfoLog(id))
            return id
        }
        val id = GLES30.glCreateProgram()
        GLES30.glAttachShader(id, shader(GLES30.GL_VERTEX_SHADER, vertex))
        GLES30.glAttachShader(id, shader(GLES30.GL_FRAGMENT_SHADER, fragment))
        GLES30.glLinkProgram(id)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) Log.e(TAG, "Link error: " + GLES30.glGetProgramInfoLog(id))
        return id
    }

    companion object {
        private const val TAG = "GlEffectProcessor"
        private const val EGL_RECORDABLE_ANDROID = 0x3142

        /** Fixed input size of the Depth Anything v2 LiteRT export. */
        const val DEPTH_INPUT_WIDTH = 686
        const val DEPTH_INPUT_HEIGHT = 518

        private fun floatBuffer(vararg values: Float): FloatBuffer =
            ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(values)
                position(0)
            }

        private const val VERTEX = """#version 300 es
in vec4 aPos;
in vec4 aTex;
uniform mat4 uTexMatrix;
out vec2 vTex;
void main() {
    gl_Position = aPos;
    vTex = (uTexMatrix * aTex).xy;
}
"""

        private const val COPY_FRAGMENT = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision mediump float;
uniform samplerExternalOES uCam;
in vec2 vTex;
out vec4 outColor;
void main() { outColor = vec4(texture(uCam, vTex).rgb, 1.0); }
"""

        private val MAIN_FRAGMENT = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
uniform samplerExternalOES uCam;
uniform mediump sampler3D uLut;
uniform sampler2D uDepth;
uniform mat4 uColor;
uniform int uLutOn;
uniform float uLutSize;
uniform int uLogOn;
uniform float uBlur;
uniform float uFocus;
uniform mat4 uDepthMatrix;
uniform float uAspect;
uniform int uShowDepth;
uniform int uZebra;
uniform int uPeak;
uniform vec2 uTexel;
in vec2 vTex;
out vec4 outColor;
${FakeLog.GLSL}
vec3 grade(vec3 c) {
    c = clamp((uColor * vec4(c, 1.0)).rgb, 0.0, 1.0);
    if (uLogOn == 1) c = fakeLog(c);
    if (uLutOn == 1) {
        vec3 s = c * ((uLutSize - 1.0) / uLutSize) + 0.5 / uLutSize;
        c = texture(uLut, s).rgb;
    }
    return c;
}
void main() {
    vec2 dUv = (uDepthMatrix * vec4(vTex, 0.0, 1.0)).xy;
    vec3 c;
    if (uBlur > 0.001) {
        float d = texture(uDepth, dUv).r;
        float coc = clamp(abs(d - uFocus) * 2.5 - 0.08, 0.0, 1.0) * uBlur;
        float radius = coc * 0.02;
        if (radius < 0.0008) {
            c = texture(uCam, vTex).rgb;
        } else {
            vec3 acc = vec3(0.0);
            for (int i = 0; i < 28; i++) {
                float r = sqrt((float(i) + 0.5) / 28.0) * radius;
                float a = float(i) * 2.39996323;
                vec2 off = vec2(cos(a), sin(a) * uAspect) * r;
                acc += texture(uCam, vTex + off).rgb;
            }
            c = acc / 28.0;
        }
    } else {
        c = texture(uCam, vTex).rgb;
    }
    c = grade(c);
    if (uShowDepth == 1) {
        float d = texture(uDepth, dUv).r;
        c = mix(c, vec3(d), 0.85);
    }
    const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);
    if (uPeak == 1) {
        // Focus peaking: strong local contrast in the sharp parts of the picture.
        vec2 t = uTexel * 1.5;
        float lx = dot(texture(uCam, vTex + vec2(t.x, 0.0)).rgb - texture(uCam, vTex - vec2(t.x, 0.0)).rgb, LUMA);
        float ly = dot(texture(uCam, vTex + vec2(0.0, t.y)).rgb - texture(uCam, vTex - vec2(0.0, t.y)).rgb, LUMA);
        float edge = smoothstep(0.16, 0.30, abs(lx) + abs(ly));
        c = mix(c, vec3(1.0, 0.839, 0.039), edge * 0.9);
    }
    if (uZebra == 1 && dot(c, LUMA) > 0.95 && mod(gl_FragCoord.x + gl_FragCoord.y, 18.0) < 9.0) {
        c = mix(c, vec3(0.0), 0.6);
    }
    outColor = vec4(c, 1.0);
}
"""
    }
}

/** The CameraX effect wrapping [GlEffectProcessor] for the given [targets]. */
class GlassCamEffect(targets: Int, processor: GlEffectProcessor) :
    CameraEffect(targets, processor.executor, processor, Consumer { Log.e("GlassCamEffect", "Effect error", it) })
