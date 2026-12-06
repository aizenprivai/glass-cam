package io.github.aizenprivai.glasscam.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPhotoTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 0xFF.toByte(), 0xD9.toByte())
    private val mp4 = ByteArray(40) { it.toByte() }

    @Test
    fun insertsXmpAfterSoiAndAppendsVideo() {
        val out = MotionPhoto.build(jpeg, mp4)
        assertEquals(0xFF.toByte(), out[0])
        assertEquals(0xD8.toByte(), out[1])
        assertEquals(0xFF.toByte(), out[2])
        assertEquals(0xE1.toByte(), out[3])
        val len = ((out[4].toInt() and 0xFF) shl 8) or (out[5].toInt() and 0xFF)
        val payload = String(out, 6, len - 2, Charsets.UTF_8)
        assertTrue(payload.startsWith("http://ns.adobe.com/xap/1.0/\u0000"))
        assertTrue(payload.contains("Item:Length=\"40\""))
        assertTrue(payload.contains("GCamera:MotionPhoto=\"1\""))
        // Original JPEG body follows the segment, video is the tail.
        assertArrayEquals(jpeg.copyOfRange(2, jpeg.size), out.copyOfRange(4 + len, 4 + len + jpeg.size - 2))
        assertArrayEquals(mp4, out.copyOfRange(out.size - mp4.size, out.size))
        assertEquals(jpeg.size + 4 + len - 2 + mp4.size, out.size)
    }
}
