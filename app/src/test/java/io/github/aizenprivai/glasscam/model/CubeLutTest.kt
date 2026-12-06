package io.github.aizenprivai.glasscam.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CubeLutTest {
    /** A 2³ LUT that swaps red and blue, written red-fastest as in the spec. */
    private val swap = """
        # comment
        TITLE "Swap"
        LUT_3D_SIZE 2
        0 0 0
        0 0 1
        0 1 0
        0 1 1
        1 0 0
        1 0 1
        1 1 0
        1 1 1
    """.trimIndent()

    @Test
    fun parsesAndInterpolates() {
        val lut = CubeLut.parse(swap)
        assertEquals("Swap", lut.title)
        assertEquals(2, lut.size)
        val out = lut.apply(0.25f, 0.5f, 0.75f)
        assertEquals(0.75f, out[0], 1e-5f)
        assertEquals(0.5f, out[1], 1e-5f)
        assertEquals(0.25f, out[2], 1e-5f)
    }

    @Test
    fun appliesDomain() {
        val text = "LUT_3D_SIZE 2\nDOMAIN_MIN 0 0 0\nDOMAIN_MAX 2 2 2\n" +
            (0 until 8).joinToString("\n") { "2 2 2" }
        assertEquals(1f, CubeLut.parse(text).data[0], 1e-6f)
    }

    @Test
    fun rejectsBadFiles() {
        assertThrows(IllegalArgumentException::class.java) { CubeLut.parse("LUT_3D_SIZE 2\n0 0 0") }
        assertThrows(IllegalArgumentException::class.java) { CubeLut.parse("LUT_1D_SIZE 16") }
        assertThrows(IllegalArgumentException::class.java) { CubeLut.parse("0 0 0") }
        assertThrows(IllegalArgumentException::class.java) { CubeLut.parse("LUT_3D_SIZE 2\n0 x 0") }
    }
}
