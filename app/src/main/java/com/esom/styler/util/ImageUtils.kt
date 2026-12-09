package com.esom.styler.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {

    /** Copies a picked gallery image into app storage so it survives the picker permission expiring. */
    fun copyUriToFile(context: Context, uri: Uri, dir: File): File {
        val out = File(dir, "pick_${UUID.randomUUID()}.jpg")
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Could not open the picked image" }
            FileOutputStream(out).use { input.copyTo(it) }
        }
        return out
    }

    /** Decodes an image file, applying its EXIF rotation and shrinking it so the long edge is at most [maxEdge]. */
    fun loadUpright(file: File, maxEdge: Int = 1600): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: error("Could not read image ${file.name}")

        val rotation = runCatching {
            when (ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)

        val rotated = if (rotation != 0f) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(rotation) }, true)
        } else decoded

        val longEdge = max(rotated.width, rotated.height)
        return if (longEdge > maxEdge) {
            val scale = maxEdge.toFloat() / longEdge
            Bitmap.createScaledBitmap(rotated, (rotated.width * scale).roundToInt(), (rotated.height * scale).roundToInt(), true)
        } else rotated
    }

    fun toJpeg(bitmap: Bitmap, quality: Int = 85): ByteArray =
        ByteArrayOutputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it); it.toByteArray() }

    fun saveJpeg(bitmap: Bitmap, dir: File, prefix: String): File {
        val f = File(dir, "${prefix}_${UUID.randomUUID()}.jpg")
        FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return f
    }

    fun saveBytes(bytes: ByteArray, dir: File, prefix: String, ext: String): File {
        val f = File(dir, "${prefix}_${UUID.randomUUID()}.$ext")
        f.writeBytes(bytes)
        return f
    }

    /**
     * Crops a region given as [ymin, xmin, ymax, xmax] on a 0–1000 scale (the convention both AIs are asked to use).
     * Adds a little padding so edges of the garment are not cut off. Returns null if the box is unusable.
     */
    fun cropNormalized(src: Bitmap, box: List<Int>?): Bitmap? {
        if (box == null || box.size != 4) return null
        val (y0, x0, y1, x1) = box
        if (y1 <= y0 || x1 <= x0) return null
        // A box covering almost the whole photo is the same as no crop.
        if ((y1 - y0) > 950 && (x1 - x0) > 950) return null
        val padY = ((y1 - y0) * 0.04f)
        val padX = ((x1 - x0) * 0.04f)
        val left = ((x0 - padX) / 1000f * src.width).roundToInt().coerceIn(0, src.width - 1)
        val top = ((y0 - padY) / 1000f * src.height).roundToInt().coerceIn(0, src.height - 1)
        val right = ((x1 + padX) / 1000f * src.width).roundToInt().coerceIn(left + 1, src.width)
        val bottom = ((y1 + padY) / 1000f * src.height).roundToInt().coerceIn(top + 1, src.height)
        if (right - left < 40 || bottom - top < 40) return null
        return Bitmap.createBitmap(src, left, top, right - left, bottom - top)
    }
}
