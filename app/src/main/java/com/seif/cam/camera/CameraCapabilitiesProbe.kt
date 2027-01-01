package com.seif.cam.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaRecorder
import android.os.Build
import android.util.Size
import com.seif.cam.model.CameraLensInfo
import kotlin.math.atan
import kotlin.math.hypot
import kotlin.math.roundToInt

object CameraCapabilitiesProbe {

    fun probeAllLenses(context: Context): List<CameraLensInfo> {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val lenses = mutableListOf<CameraLensInfo>()
        val seenIds = mutableSetOf<String>()

        val logicalIds = runCatching { manager.cameraIdList }.getOrDefault(emptyArray()).toList()
        val candidateIds = LinkedHashSet<String>(logicalIds)

        // Also probe physical sub-camera IDs on Android 9+ (Honor / MagicOS multi-lens setups)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            for (id in logicalIds) {
                runCatching {
                    val chars = manager.getCameraCharacteristics(id)
                    chars.physicalCameraIds.forEach { physId ->
                        candidateIds.add(physId)
                    }
                }
            }
        }

        // Gentle probe of common hidden auxiliary lens IDs ("2", "3", "4") on OEM skins
        for (extraId in listOf("2", "3", "4")) {
            if (!candidateIds.contains(extraId)) {
                val ok = runCatching { manager.getCameraCharacteristics(extraId) }.isSuccess
                if (ok) candidateIds.add(extraId)
            }
        }

        for (id in candidateIds) {
            if (!seenIds.add(id)) continue
            val info = runCatching { inspectCamera(manager, id) }.getOrNull() ?: continue
            // Skip duplicate back logical wrappers only if they have exact same focal length as an existing non-primary ID
            lenses += info
        }

        val backCandidates = lenses.filter { !it.isFront }
            .distinctBy { "${it.focalLengthMm.roundToInt()}_${it.maxJpegSize.width}x${it.maxJpegSize.height}" }
        val mainBack = backCandidates.maxByOrNull { it.maxJpegSize.width.toLong() * it.maxJpegSize.height.toLong() }

        val labeledBack = backCandidates.map { lens ->
            val pixels = lens.maxJpegSize.width.toLong() * lens.maxJpegSize.height.toLong()
            val label = when {
                lens.cameraId == mainBack?.cameraId -> "1x"
                lens.focalLengthMm < 19f -> "0.6x"
                pixels <= 2_600_000L && backCandidates.size >= 2 -> "MACRO"
                lens.focalLengthMm > 42f -> "${(lens.focalLengthMm / 24f).roundToInt().coerceAtLeast(2)}x"
                else -> "AUX"
            }
            lens.copy(displayName = label)
        }.sortedBy {
            when (it.displayName) {
                "0.6x" -> 0
                "1x" -> 1
                "MACRO" -> 2
                else -> 3
            }
        }
        val sortedFront = lenses.filter { it.isFront }
            .distinctBy { "${it.focalLengthMm.roundToInt()}_${it.maxJpegSize.width}x${it.maxJpegSize.height}" }
        val labeledFront = sortedFront.map { it.copy(displayName = "SELFIE") }

        return labeledBack + labeledFront
    }

    private fun inspectCamera(manager: CameraManager, cameraId: String): CameraLensInfo {
        val chars = manager.getCameraCharacteristics(cameraId)
        val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK
        val isFront = facing == CameraCharacteristics.LENS_FACING_FRONT

        val hwLevel = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
            else -> "UNKNOWN"
        }

        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val supportsRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        val supportsManualSensor = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)

        val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0)
        val supportsOis = oisModes.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON)

        val eisModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)
        val supportsEis = eisModes.contains(CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON)
        val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

        val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f

        val maxZoom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.upper ?: 4f
        } else {
            chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 4f
        }

        val evRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
        val evStep = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat() ?: 0.33f

        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val standardJpegs = map?.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()
        val highResJpegs = map?.getHighResolutionOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()
        val allJpegs = (standardJpegs + highResJpegs).distinctBy { "${it.width}x${it.height}" }
        val maxJpeg = allJpegs.maxByOrNull { it.width.toLong() * it.height.toLong() } ?: Size(3264, 2448)

        val videoSizes = map?.getOutputSizes(MediaRecorder::class.java)?.toList().orEmpty()
            .filter { it.width >= 1280 && it.height >= 720 }
            .sortedByDescending { it.width.toLong() * it.height.toLong() }
            .distinctBy { "${it.width}x${it.height}" }

        val physicalFocal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 4.5f
        val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val eq35mm = if (sensorSize != null && sensorSize.width > 0f && sensorSize.height > 0f) {
            val diag = hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble())
            val fov = 2.0 * atan(diag / (2.0 * physicalFocal))
            val eq = (43.2666 / (2.0 * kotlin.math.tan(fov / 2.0))).toFloat()
            eq.coerceIn(10f, 200f)
        } else {
            24f
        }

        val aperture = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull() ?: 1.9f
        val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90

        return CameraLensInfo(
            cameraId = cameraId,
            isFront = isFront,
            displayName = if (isFront) "SELFIE" else "1x",
            focalLengthMm = eq35mm,
            aperture = aperture,
            hardwareLevel = hwLevel,
            supportsRaw = supportsRaw,
            supportsManualSensor = supportsManualSensor,
            supportsOis = supportsOis,
            supportsEis = supportsEis,
            hasFlash = hasFlash,
            isoMin = isoRange?.lower ?: 100,
            isoMax = (isoRange?.upper ?: 3200).coerceAtMost(12800),
            exposureMinNs = expRange?.lower ?: 100_000L,
            exposureMaxNs = (expRange?.upper ?: 1_000_000_000L).coerceAtMost(10_000_000_000L),
            minFocusDistance = minFocus,
            maxZoom = maxZoom.coerceAtLeast(1f),
            evMin = evRange?.lower ?: -6,
            evMax = evRange?.upper ?: 6,
            evStep = evStep,
            maxJpegSize = maxJpeg,
            highResAvailable = highResJpegs.isNotEmpty(),
            supportedVideoSizes = videoSizes,
            sensorOrientation = sensorOrientation
        )
    }

    fun buildDiagnosticsReport(lenses: List<CameraLensInfo>): String {
        val sb = StringBuilder()
        sb.appendLine("Seif Cam v1.3.0 — Honor / Android Camera2 Report")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        sb.appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        sb.appendLine("Detected Lenses: ${lenses.size}")
        sb.appendLine()
        lenses.forEach { l ->
            sb.appendLine("[Camera ID ${l.cameraId}] ${l.displayName} (${if (l.isFront) "Front" else "Back"})")
            sb.appendLine("  • Hardware Level: ${l.hardwareLevel}")
            sb.appendLine("  • RAW (DNG): ${if (l.supportsRaw) "Supported" else "No"}")
            sb.appendLine("  • Manual Sensor: ${if (l.supportsManualSensor) "Supported" else "Limited"}")
            sb.appendLine("  • OIS: ${if (l.supportsOis) "Yes" else "No"}  •  EIS: ${if (l.supportsEis) "Yes" else "No"}  •  Flash: ${if (l.hasFlash) "Yes" else "No"}")
            sb.appendLine("  • Focal Eq: ${l.focalLengthMm.toInt()}mm  f/${String.format("%.1f", l.aperture)}")
            sb.appendLine("  • ISO: ${l.isoMin} – ${l.isoMax}")
            sb.appendLine("  • Max JPEG: ${l.maxJpegSize.width}×${l.maxJpegSize.height}${if (l.highResAvailable) " (High-Res)" else ""}")
            sb.appendLine("  • Video: ${l.supportedVideoSizes.take(4).joinToString { "${it.width}x${it.height}" }}")
            sb.appendLine()
        }
        return sb.toString()
    }
}
