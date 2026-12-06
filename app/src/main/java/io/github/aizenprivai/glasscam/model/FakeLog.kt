package io.github.aizenprivai.glasscam.model

import kotlin.math.ln
import kotlin.math.pow

/**
 * "Fake log": turns the camera's display-referred (sRGB) picture into flat, log-encoded
 * footage. The sRGB transfer is undone to get approximately scene-linear light, which is then
 * encoded with the published Apple Log curve. It is an approximation (the camera has already
 * tone-mapped the image), hence "fake"; a LUT made for Apple Log restores a normal look.
 *
 * The same maths runs in the GL shader ([GLSL]); this Kotlin copy is used by tests.
 */
object FakeLog {
    private const val R0 = -0.05641088f
    private const val RT = 0.01f
    private const val C = 47.28711236f
    private const val B = 0.00964052f
    private const val GAMMA = 0.08550479f
    private const val BETA = 0.69336945f

    /** sRGB-encoded value (0..1) to linear light. */
    fun srgbToLinear(v: Float): Float =
        if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)

    /** Linear light to Apple Log. */
    fun linearToLog(r: Float): Float = when {
        r >= RT -> GAMMA * (ln(r + B) / ln(2f)) + BETA
        r >= R0 -> C * (r - R0) * (r - R0)
        else -> 0f
    }

    fun encode(srgb: Float): Float = linearToLog(srgbToLinear(srgb))

    /** GLSL function `vec3 fakeLog(vec3 c)` matching [encode]. */
    const val GLSL = """
vec3 srgbToLinear(vec3 v) {
    vec3 lo = v / 12.92;
    vec3 hi = pow((v + 0.055) / 1.055, vec3(2.4));
    return mix(hi, lo, vec3(lessThanEqual(v, vec3(0.04045))));
}
vec3 fakeLog(vec3 c) {
    vec3 r = srgbToLinear(clamp(c, 0.0, 1.0));
    vec3 logPart = 0.08550479 * log2(r + 0.00964052) + 0.69336945;
    vec3 toePart = 47.28711236 * (r + 0.05641088) * (r + 0.05641088);
    return mix(toePart, logPart, vec3(greaterThanEqual(r, vec3(0.01))));
}
"""
}
