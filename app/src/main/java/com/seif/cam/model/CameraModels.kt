package com.seif.cam.model

import android.net.Uri
import android.util.Size

enum class CameraMode(val label: String) {
    PHOTO("PHOTO"),
    PRO("PRO"),
    NIGHT("NIGHT"),
    VIDEO("VIDEO")
}

enum class FlashMode(val label: String) {
    OFF("OFF"),
    AUTO("AUTO"),
    ON("ON"),
    TORCH("TORCH")
}

enum class GridType(val labelAr: String) {
    OFF("بدون شبكة"),
    THIRDS("قاعدة الأثلاث (3×3)"),
    GOLDEN("النسبة الذهبية"),
    FOUR_BY_FOUR("شبكة 4×4"),
    CROSSHAIR("علامة المنتصف")
}

enum class TimerMode(val seconds: Int, val label: String) {
    OFF(0, "OFF"),
    THREE(3, "3s"),
    FIVE(5, "5s"),
    TEN(10, "10s")
}

enum class WhiteBalancePreset(val label: String, val kelvin: Int) {
    AUTO("AUTO", 0),
    TUNGSTEN("2800K", 2800),
    FLUORESCENT("4000K", 4000),
    DAYLIGHT("5500K", 5500),
    CLOUDY("6500K", 6500),
    SHADE("7500K", 7500)
}

enum class VideoResolution(val label: String, val width: Int, val height: Int, val bitrateMbps: Int) {
    UHD_4K("4K", 3840, 2160, 40),
    FHD_1080("1080p", 1920, 1080, 18),
    HD_720("720p", 1280, 720, 10)
}

enum class ProParameter(val label: String) {
    ISO("ISO"),
    SHUTTER("S"),
    EV("EV"),
    WB("WB"),
    FOCUS("MF")
}

data class CameraLensInfo(
    val cameraId: String,
    val isFront: Boolean,
    val displayName: String,
    val focalLengthMm: Float,
    val aperture: Float,
    val hardwareLevel: String,
    val supportsRaw: Boolean,
    val supportsManualSensor: Boolean,
    val supportsOis: Boolean,
    val supportsEis: Boolean = false,
    val hasFlash: Boolean = false,
    val isoMin: Int,
    val isoMax: Int,
    val exposureMinNs: Long,
    val exposureMaxNs: Long,
    val minFocusDistance: Float,
    val maxZoom: Float,
    val evMin: Int,
    val evMax: Int,
    val evStep: Float,
    val maxJpegSize: Size,
    val highResAvailable: Boolean = false,
    val supportedVideoSizes: List<Size>,
    val sensorOrientation: Int
)

data class ManualSettings(
    val iso: Int? = null,
    val shutterSpeedNs: Long? = null,
    val exposureCompIndex: Int = 0,
    val whiteBalancePreset: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val manualFocusDistance: Float? = null,
    val aeAfLocked: Boolean = false
)

data class ShotMetadata(
    val iso: Int? = null,
    val shutterSpeedNs: Long? = null,
    val aperture: Float = 1.9f,
    val focalLengthMm: Float = 24f,
    val lookName: String = "Natural",
    val deviceModel: String = ""
) {
    fun formatExifLine(): String {
        val parts = mutableListOf<String>()
        if (aperture > 0f) parts += "f/${String.format("%.1f", aperture)}"
        shutterSpeedNs?.let { ns ->
            parts += formatShutter(ns)
        }
        iso?.let { parts += "ISO $it" }
        if (focalLengthMm > 0f) parts += "${focalLengthMm.toInt()}mm"
        return parts.joinToString("  •  ")
    }

    companion object {
        fun formatShutter(ns: Long): String {
            if (ns <= 0L) return "AUTO"
            val sec = ns / 1_000_000_000.0
            return if (sec >= 0.5) {
                String.format("%.1fs", sec)
            } else {
                val denom = (1.0 / sec).toInt().coerceAtLeast(1)
                "1/${denom}s"
            }
        }
    }
}

data class MediaItem(
    val uri: Uri,
    val displayName: String,
    val isVideo: Boolean,
    val isRaw: Boolean,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L
)

data class HudState(
    val histogram: FloatArray = FloatArray(32),
    val rollDegrees: Float = 0f,
    val isLevel: Boolean = true,
    val overexposedPercent: Float = 0f
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HudState) return false
        return rollDegrees == other.rollDegrees &&
            isLevel == other.isLevel &&
            overexposedPercent == other.overexposedPercent &&
            histogram.contentEquals(other.histogram)
    }

    override fun hashCode(): Int {
        var result = histogram.contentHashCode()
        result = 31 * result + rollDegrees.hashCode()
        result = 31 * result + isLevel.hashCode()
        result = 31 * result + overexposedPercent.hashCode()
        return result
    }
}

enum class AppScreen {
    CAMERA,
    GALLERY,
    SETTINGS,
    DIAGNOSTICS
}
