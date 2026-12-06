package io.github.aizenprivai.glasscam.camera

import java.io.ByteArrayOutputStream

/**
 * Builds a Motion Photo (the open format used by Android galleries for "live" photos):
 * the JPEG gets an XMP block describing a container, and the MP4 clip is appended after the
 * JPEG data. Viewers that do not know the format still show the still image.
 */
object MotionPhoto {
    private const val XMP_HEADER = "http://ns.adobe.com/xap/1.0/\u0000"

    fun xmp(videoLength: Int): String =
        """<x:xmpmeta xmlns:x="adobe:ns:meta/" x:xmptk="Glass Cam">""" +
            """<rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">""" +
            """<rdf:Description rdf:about=""""" +
            """ xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"""" +
            """ xmlns:Container="http://ns.google.com/photos/1.0/container/"""" +
            """ xmlns:Item="http://ns.google.com/photos/1.0/container/item/"""" +
            """ GCamera:MotionPhoto="1" GCamera:MotionPhotoVersion="1"""" +
            """ GCamera:MotionPhotoPresentationTimestampUs="0">""" +
            "<Container:Directory><rdf:Seq>" +
            """<rdf:li rdf:parseType="Resource"><Container:Item Item:Mime="image/jpeg" Item:Semantic="Primary"""" +
            """ Item:Length="0" Item:Padding="0"/></rdf:li>""" +
            """<rdf:li rdf:parseType="Resource"><Container:Item Item:Mime="video/mp4" Item:Semantic="MotionPhoto"""" +
            """ Item:Length="$videoLength" Item:Padding="0"/></rdf:li>""" +
            "</rdf:Seq></Container:Directory></rdf:Description></rdf:RDF></x:xmpmeta>"

    /** Returns [jpeg] with an XMP APP1 segment inserted after SOI and [mp4] appended. */
    fun build(jpeg: ByteArray, mp4: ByteArray): ByteArray {
        require(jpeg.size > 2 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) { "Not a JPEG" }
        val payload = (XMP_HEADER + xmp(mp4.size)).toByteArray(Charsets.UTF_8)
        val segmentLength = payload.size + 2
        require(segmentLength <= 0xFFFF) { "XMP too large" }
        val out = ByteArrayOutputStream(jpeg.size + payload.size + mp4.size + 4)
        out.write(jpeg, 0, 2)
        out.write(0xFF)
        out.write(0xE1)
        out.write(segmentLength shr 8)
        out.write(segmentLength and 0xFF)
        out.write(payload)
        out.write(jpeg, 2, jpeg.size - 2)
        out.write(mp4)
        return out.toByteArray()
    }
}
