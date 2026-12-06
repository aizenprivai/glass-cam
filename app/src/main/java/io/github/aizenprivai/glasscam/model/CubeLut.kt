package io.github.aizenprivai.glasscam.model

/**
 * A 3D colour lookup table read from an Adobe/Resolve `.cube` file.
 *
 * [data] holds `size³` RGB triples, red varying fastest, then green, then blue: the order of
 * the file and of an OpenGL 3D texture (x = red, y = green, z = blue). Values are normalised
 * to the file's domain so the shader can sample them directly.
 */
class CubeLut(val title: String?, val size: Int, val data: FloatArray) {
    init {
        require(data.size == size * size * size * 3) { "LUT data does not match size $size" }
    }

    /** Looks up [r],[g],[b] (0..1) with trilinear interpolation, like the GPU does. */
    fun apply(r: Float, g: Float, b: Float): FloatArray {
        val n = size - 1
        val fr = r.coerceIn(0f, 1f) * n
        val fg = g.coerceIn(0f, 1f) * n
        val fb = b.coerceIn(0f, 1f) * n
        val r0 = fr.toInt().coerceAtMost(n - 1).coerceAtLeast(0)
        val g0 = fg.toInt().coerceAtMost(n - 1).coerceAtLeast(0)
        val b0 = fb.toInt().coerceAtMost(n - 1).coerceAtLeast(0)
        val dr = fr - r0
        val dg = fg - g0
        val db = fb - b0
        val out = FloatArray(3)
        for (c in 0 until 3) {
            fun v(ri: Int, gi: Int, bi: Int) = data[((bi * size + gi) * size + ri) * 3 + c]
            val c00 = v(r0, g0, b0) * (1 - dr) + v(r0 + 1, g0, b0) * dr
            val c10 = v(r0, g0 + 1, b0) * (1 - dr) + v(r0 + 1, g0 + 1, b0) * dr
            val c01 = v(r0, g0, b0 + 1) * (1 - dr) + v(r0 + 1, g0, b0 + 1) * dr
            val c11 = v(r0, g0 + 1, b0 + 1) * (1 - dr) + v(r0 + 1, g0 + 1, b0 + 1) * dr
            val c0 = c00 * (1 - dg) + c10 * dg
            val c1 = c01 * (1 - dg) + c11 * dg
            out[c] = c0 * (1 - db) + c1 * db
        }
        return out
    }

    companion object {
        /** Largest LUT accepted (65³ is the usual maximum). */
        const val MAX_SIZE = 65

        /**
         * Parses a `.cube` file. Supports `TITLE`, `LUT_3D_SIZE`, `DOMAIN_MIN`, `DOMAIN_MAX` and
         * comments; 1D LUTs are rejected.
         * @throws IllegalArgumentException with a readable message when the file is invalid.
         */
        fun parse(text: String): CubeLut {
            var title: String? = null
            var size = 0
            val min = floatArrayOf(0f, 0f, 0f)
            val max = floatArrayOf(1f, 1f, 1f)
            var values: FloatArray? = null
            var count = 0
            text.lineSequence().forEachIndexed { index, raw ->
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) return@forEachIndexed
                val parts = line.split(Regex("\\s+"))
                when (parts[0].uppercase()) {
                    "TITLE" -> title = line.substringAfter(' ').trim().trim('"')
                    "LUT_3D_SIZE" -> {
                        size = parts.getOrNull(1)?.toIntOrNull() ?: 0
                        require(size in 2..MAX_SIZE) { "Unsupported LUT_3D_SIZE ${parts.getOrNull(1)}" }
                        values = FloatArray(size * size * size * 3)
                    }
                    "LUT_1D_SIZE" -> throw IllegalArgumentException("1D LUTs are not supported")
                    "DOMAIN_MIN" -> readTriple(parts, index).copyInto(min)
                    "DOMAIN_MAX" -> readTriple(parts, index).copyInto(max)
                    "LUT_3D_INPUT_RANGE" -> {
                        val lo = parts.getOrNull(1)?.toFloatOrNull() ?: 0f
                        val hi = parts.getOrNull(2)?.toFloatOrNull() ?: 1f
                        min.fill(lo)
                        max.fill(hi)
                    }
                    else -> {
                        val first = parts[0].toFloatOrNull()
                        if (first == null) return@forEachIndexed // unknown keyword: ignore
                        val target = values ?: throw IllegalArgumentException("Data before LUT_3D_SIZE")
                        require(count < target.size / 3) { "Too many entries in LUT" }
                        val triple = readTriple(parts, index, offset = 0)
                        for (c in 0 until 3) target[count * 3 + c] = triple[c]
                        count++
                    }
                }
            }
            val data = values ?: throw IllegalArgumentException("Missing LUT_3D_SIZE")
            require(count == size * size * size) { "Expected ${size * size * size} entries, found $count" }
            for (i in data.indices) {
                val c = i % 3
                data[i] = (data[i] - min[c]) / (max[c] - min[c])
            }
            return CubeLut(title, size, data)
        }

        private fun readTriple(parts: List<String>, line: Int, offset: Int = 1): FloatArray {
            require(parts.size >= offset + 3) { "Line ${line + 1}: expected three numbers" }
            return FloatArray(3) { i ->
                parts[offset + i].toFloatOrNull()
                    ?: throw IllegalArgumentException("Line ${line + 1}: '${parts[offset + i]}' is not a number")
            }
        }
    }
}
