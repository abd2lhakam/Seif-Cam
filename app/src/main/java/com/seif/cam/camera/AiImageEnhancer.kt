package com.seif.cam.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class AiEnhanceLevel(val label: String, val labelAr: String) {
    OFF("OFF", "مغلق"),
    AUTO("AI", "ذكي متوازن"),
    PRO("AI+", "احترافي فائق")
}

object AiImageEnhancer {

    /**
     * Applies hybrid digital zoom crop (beyond hardware maxZoom) + local computational
     * enhancement (auto dynamic range, shadow recovery, edge-aware denoise, adaptive
     * unsharp mask sharpening, and natural vibrance) completely offline on-device.
     */
    suspend fun enhanceAndCrop(
        jpegBytes: ByteArray,
        extraDigitalCropFactor: Float,
        enhanceLevel: AiEnhanceLevel,
        jpegQuality: Int
    ): ByteArray = withContext(Dispatchers.Default) {
        val needsCrop = extraDigitalCropFactor > 1.02f
        val needsAi = enhanceLevel != AiEnhanceLevel.OFF
        if (!needsCrop && !needsAi) return@withContext jpegBytes

        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(jpegBytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val decoded = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
            ?: return@withContext jpegBytes

        var working = rotateIfNeeded(decoded, orientation)
        if (working !== decoded) decoded.recycle()

        // 1. Hybrid zoom crop + smooth upscale back to crisp output resolution
        if (needsCrop) {
            val cropFactor = extraDigitalCropFactor.coerceIn(1f, 25f)
            val srcW = working.width
            val srcH = working.height
            val cropW = (srcW / cropFactor).toInt().coerceAtLeast(64)
            val cropH = (srcH / cropFactor).toInt().coerceAtLeast(64)
            val left = ((srcW - cropW) / 2).coerceAtLeast(0)
            val top = ((srcH - cropH) / 2).coerceAtLeast(0)
            val cropped = Bitmap.createBitmap(working, left, top, cropW, cropH)
            working.recycle()

            // Upscale moderately to preserve crispness without bloated blurry files
            val targetW = srcW.coerceAtMost(2400)
            val targetH = ((targetW.toFloat() * cropH) / cropW).toInt().coerceAtLeast(64)
            val upscaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
            cropped.recycle()
            working = upscaled
        }

        // 2. Local computational AI enhancement pipeline
        if (needsAi) {
            val strength = if (enhanceLevel == AiEnhanceLevel.PRO) 1.0f else 0.65f
            val zoomBoost = if (needsCrop) 0.35f else 0f
            val enhanced = applyComputationalPipeline(working, strength, zoomBoost)
            working.recycle()
            working = enhanced
        }

        val baos = ByteArrayOutputStream()
        working.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(85, 100), baos)
        working.recycle()
        baos.toByteArray()
    }

    private fun applyComputationalPipeline(
        src: Bitmap,
        strength: Float,
        extraSharpenBoost: Float
    ): Bitmap {
        val w = src.width
        val h = src.height
        val total = w * h
        val pixels = IntArray(total)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        // Compute fast luminance histogram (sampled) for auto dynamic range / black-white points
        val hist = IntArray(256)
        val step = max(1, total / 60_000)
        var sampled = 0
        var i = 0
        while (i < total) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val luma = ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255)
            hist[luma]++
            sampled++
            i += step
        }

        val lowTarget = (sampled * 0.015f).toInt()
        val highTarget = (sampled * 0.988f).toInt()
        var acc = 0
        var pLow = 0
        var pHigh = 255
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= lowTarget) {
                pLow = v
                break
            }
        }
        acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= highTarget) {
                pHigh = v
                break
            }
        }

        // Keep tone stretch gentle and natural
        val minStretch = pLow.coerceIn(0, 38)
        val maxStretch = pHigh.coerceIn(210, 255)
        val span = (maxStretch - minStretch).coerceAtLeast(150).toFloat()

        // Precompute LUT: tone stretch + shadow lift + subtle S-curve highlight protection
        val gamma = 1.0f - (0.14f * strength) // gently lift midtones/shadows
        val lut = IntArray(256) { v ->
            val norm = ((v - minStretch) / span).coerceIn(0f, 1f)
            val lifted = norm.pow(gamma)
            // Soft S-curve for flagship micro-contrast
            val scurve = lifted * lifted * (3f - 2f * lifted)
            val blended = lifted * (1f - 0.28f * strength) + scurve * (0.28f * strength)
            val out = v * (1f - strength * 0.72f) + (blended * 255f) * (strength * 0.72f)
            out.toInt().coerceIn(0, 255)
        }

        // Apply LUT + smart vibrance (boosts muted colors more than already saturated ones)
        val tonePixels = IntArray(total)
        val vibranceGain = 0.24f * strength
        for (idx in 0 until total) {
            val p = pixels[idx]
            var r = lut[(p shr 16) and 0xFF]
            var g = lut[(p shr 8) and 0xFF]
            var b = lut[p and 0xFF]

            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val sat = if (maxC > 0) (maxC - minC).toFloat() / maxC.toFloat() else 0f
            val boost = (1f - sat) * vibranceGain
            val avg = (r + g + b) / 3f
            r = (r + (r - avg) * boost).toInt().coerceIn(0, 255)
            g = (g + (g - avg) * boost).toInt().coerceIn(0, 255)
            b = (b + (b - avg) * boost).toInt().coerceIn(0, 255)

            tonePixels[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        // Fast edge-aware denoise + adaptive unsharp mask sharpening (3×3 neighborhood)
        val outPixels = tonePixels.clone()
        val sharpenAmount = (0.58f * strength + extraSharpenBoost).coerceIn(0f, 1.35f)
        val denoiseThreshold = (14 + (10 * strength)).toInt()

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = tonePixels[idx]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                val n = tonePixels[idx - w]
                val s = tonePixels[idx + w]
                val l = tonePixels[idx - 1]
                val rPx = tonePixels[idx + 1]

                val blurR = (((n shr 16) and 0xFF) + ((s shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((rPx shr 16) and 0xFF)) shr 2
                val blurG = (((n shr 8) and 0xFF) + ((s shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((rPx shr 8) and 0xFF)) shr 2
                val blurB = ((n and 0xFF) + (s and 0xFF) + (l and 0xFF) + (rPx and 0xFF)) shr 2

                val diffR = cr - blurR
                val diffG = cg - blurG
                val diffB = cb - blurB
                val maxDiff = max(abs(diffR), max(abs(diffG), abs(diffB)))

                val outR: Int
                val outG: Int
                val outB: Int
                if (maxDiff < denoiseThreshold) {
                    // Smooth flat noisy areas (sky / shadows / walls)
                    outR = (cr * 3 + blurR) shr 2
                    outG = (cg * 3 + blurG) shr 2
                    outB = (cb * 3 + blurB) shr 2
                } else {
                    // Sharpen real edges cleanly
                    outR = (cr + (diffR * sharpenAmount).toInt()).coerceIn(0, 255)
                    outG = (cg + (diffG * sharpenAmount).toInt()).coerceIn(0, 255)
                    outB = (cb + (diffB * sharpenAmount).toInt()).coerceIn(0, 255)
                }

                outPixels[idx] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }

        val outBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        outBitmap.setPixels(outPixels, 0, w, 0, 0, w, h)
        return outBitmap
    }

    private fun rotateIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
        }
        if (m.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }
}
