package io.github.aizenprivai.glasscam.camera

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Saves captures under DCIM/GlassCam and finds the latest one for the gallery thumbnail. */
object MediaSaver {
    const val ALBUM = "DCIM/GlassCam"

    fun fileName(prefix: String = "GLASS"): String =
        prefix + "_" + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())

    /**
     * Writes [jpeg] (and, for a Live photo, [motionClip] as a Motion Photo) to MediaStore.
     * @return the new item's uri, or null when the write failed.
     */
    fun savePhoto(context: Context, jpeg: ByteArray, motionClip: File?): Uri? {
        val clip = motionClip?.takeIf { it.exists() && it.length() > 0 }?.readBytes()
        val bytes = if (clip != null) MotionPhoto.build(jpeg, clip) else jpeg
        val name = fileName() + if (clip != null) ".MP.jpg" else ".jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, ALBUM)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("No output stream")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        } finally {
            motionClip?.delete()
        }
    }

    /** Encodes a bitmap as JPEG. */
    fun encodeJpeg(bitmap: Bitmap, quality: Int = 95): ByteArray =
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            out.toByteArray()
        }

    /** Draws a discreet "Shot on Glass Cam" mark in the bottom-left corner. */
    fun watermark(bitmap: Bitmap): Bitmap {
        val out = if (bitmap.isMutable) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val size = out.width * 0.028f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 220
            textSize = size
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(size * 0.25f, 0f, 0f, Color.argb(120, 0, 0, 0))
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xFF, 0xD6, 0x0A) }
        val x = size * 1.4f
        val y = out.height - size * 1.4f
        canvas.drawCircle(x, y - size * 0.35f, size * 0.32f, dot)
        canvas.drawText("Shot on Glass Cam", x + size * 0.7f, y, paint)
        return out
    }

    /** The newest Glass Cam photo or video and a small thumbnail of it. */
    fun latest(context: Context): Pair<Uri, Bitmap>? {
        val resolver = context.contentResolver
        val candidates = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        ).mapNotNull { collection ->
            resolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                arrayOf("$ALBUM%"),
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            )?.use { c ->
                if (c.moveToFirst()) ContentUris.withAppendedId(collection, c.getLong(0)) to c.getLong(1) else null
            }
        }
        val uri = candidates.maxByOrNull { it.second }?.first ?: return null
        return try {
            uri to resolver.loadThumbnail(uri, Size(192, 192), null)
        } catch (e: Exception) {
            null
        }
    }
}
