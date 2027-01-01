package com.seif.cam.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import androidx.exifinterface.media.ExifInterface
import com.seif.cam.model.ShotMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

object ImageProcessor {

    suspend fun processJpeg(
        rawJpegBytes: ByteArray,
        look: ColorLook,
        lookIntensity: Float,
        mirrorHorizontal: Boolean,
        watermarkEnabled: Boolean,
        metadata: ShotMetadata,
        jpegQuality: Int
    ): ByteArray = withContext(Dispatchers.Default) {
        val needsLook = look.id != "natural" && lookIntensity > 0.01f
        if (!needsLook && !mirrorHorizontal && !watermarkEnabled) {
            return@withContext rawJpegBytes
        }

        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(rawJpegBytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val decoded = BitmapFactory.decodeByteArray(rawJpegBytes, 0, rawJpegBytes.size)
            ?: return@withContext rawJpegBytes

        val oriented = applyExifTransform(decoded, orientation, mirrorHorizontal)
        if (oriented !== decoded) decoded.recycle()

        val colorFiltered = if (needsLook) {
            val out = Bitmap.createBitmap(oriented.width, oriented.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(look.toBlendedMatrix(lookIntensity))
            }
            canvas.drawBitmap(oriented, 0f, 0f, paint)
            oriented.recycle()
            out
        } else {
            oriented
        }

        val finalBitmap = if (watermarkEnabled) {
            val withFrame = drawSignatureWatermark(colorFiltered, metadata)
            colorFiltered.recycle()
            withFrame
        } else {
            colorFiltered
        }

        val baos = ByteArrayOutputStream()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(80, 100), baos)
        finalBitmap.recycle()
        baos.toByteArray()
    }

    suspend fun mergeNightFrames(
        framesBytes: List<ByteArray>,
        jpegQuality: Int
    ): ByteArray = withContext(Dispatchers.Default) {
        if (framesBytes.isEmpty()) return@withContext ByteArray(0)
        if (framesBytes.size == 1) return@withContext framesBytes.first()

        // Decode down to capped resolution only if memory is tight
        val opts = BitmapFactory.Options().apply { inMutable = false }
        val bitmaps = framesBytes.mapNotNull { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }.getOrNull()
        }
        if (bitmaps.isEmpty()) return@withContext framesBytes.first()
        if (bitmaps.size == 1) {
            val baos = ByteArrayOutputStream()
            bitmaps[0].compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos)
            bitmaps[0].recycle()
            return@withContext baos.toByteArray()
        }

        val w = bitmaps[0].width
        val h = bitmaps[0].height
        val count = bitmaps.size

        // Fast row-based multi-frame average with subtle shadow lift & highlight protection
        val acc = IntArray(w * 3)
        val rowPixels = IntArray(w)
        val outBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val outRow = IntArray(w)

        for (y in 0 until h) {
            acc.fill(0)
            for (b in bitmaps) {
                if (b.width == w && b.height == h) {
                    b.getPixels(rowPixels, 0, w, 0, y, w, 1)
                    var idx = 0
                    for (x in 0 until w) {
                        val p = rowPixels[x]
                        acc[idx++] += (p shr 16) and 0xFF
                        acc[idx++] += (p shr 8) and 0xFF
                        acc[idx++] += p and 0xFF
                    }
                }
            }
            var idx = 0
            for (x in 0 until w) {
                val rAvg = acc[idx++] / count
                val gAvg = acc[idx++] / count
                val bAvg = acc[idx++] / count
                // Subtle S-curve night clarity boost
                val r = liftShadow(rAvg)
                val g = liftShadow(gAvg)
                val b = liftShadow(bAvg)
                outRow[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            outBitmap.setPixels(outRow, 0, w, 0, y, w, 1)
        }

        bitmaps.forEach { it.recycle() }

        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(framesBytes.first())).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotated = applyExifTransform(outBitmap, orientation, false)
        if (rotated !== outBitmap) outBitmap.recycle()

        val baos = ByteArrayOutputStream()
        rotated.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(85, 100), baos)
        rotated.recycle()
        baos.toByteArray()
    }

    private fun liftShadow(v: Int): Int {
        // Gentle lift for deep shadows while protecting bright highlights
        val norm = v / 255f
        val lifted = if (norm < 0.5f) {
            norm + (0.045f * norm * (1f - norm * 2f))
        } else {
            norm
        }
        return min(255, max(0, (lifted * 255f).toInt()))
    }

    private fun applyExifTransform(
        bitmap: Bitmap,
        orientation: Int,
        mirrorHorizontal: Boolean
    ): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
        }
        if (mirrorHorizontal) {
            m.postScale(-1f, 1f)
        }
        if (m.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    private fun drawSignatureWatermark(src: Bitmap, metadata: ShotMetadata): Bitmap {
        val frameHeight = (src.height * 0.085f).toInt().coerceIn(110, 340)
        val out = Bitmap.createBitmap(src.width, src.height + frameHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.parseColor("#0A0A0A"))
        canvas.drawBitmap(src, 0f, 0f, null)

        val padH = (src.width * 0.04f).coerceAtLeast(36f)
        val centerY = src.height + frameHeight * 0.5f

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (frameHeight * 0.30f).coerceIn(26f, 84f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2EE59D")
        }
        val devicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8E959C")
            textSize = (frameHeight * 0.17f).coerceIn(16f, 44f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val exifPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5E9EC")
            textSize = (frameHeight * 0.21f).coerceIn(18f, 52f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }

        val dotRadius = frameHeight * 0.065f
        canvas.drawCircle(padH + dotRadius, centerY - frameHeight * 0.09f, dotRadius, dotPaint)
        canvas.drawText("SEIF CAM", padH + dotRadius * 3.1f, centerY - frameHeight * 0.01f, brandPaint)

        val subLine = if (metadata.lookName != "Natural") {
            "${metadata.deviceModel.ifBlank { "HONOR" }}  •  ${metadata.lookName}"
        } else {
            metadata.deviceModel.ifBlank { "PRO EDITION" }
        }
        canvas.drawText(subLine, padH + dotRadius * 3.1f, centerY + frameHeight * 0.24f, devicePaint)

        val exifLine = metadata.formatExifLine()
        if (exifLine.isNotBlank()) {
            canvas.drawText(exifLine, src.width - padH, centerY + frameHeight * 0.07f, exifPaint)
        }

        return out
    }
}
