package com.seif.cam.data

import android.content.Context
import android.content.SharedPreferences
import com.seif.cam.model.GridType
import com.seif.cam.model.VideoResolution

class SeifCamSettings(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("seif_cam_prefs", Context.MODE_PRIVATE)

    var gridType: GridType
        get() = runCatching {
            GridType.valueOf(prefs.getString("grid_type", GridType.THIRDS.name) ?: GridType.THIRDS.name)
        }.getOrDefault(GridType.THIRDS)
        set(value) = prefs.edit().putString("grid_type", value.name).apply()

    var showHistogram: Boolean
        get() = prefs.getBoolean("show_histogram", true)
        set(value) = prefs.edit().putBoolean("show_histogram", value).apply()

    var showLevel: Boolean
        get() = prefs.getBoolean("show_level", true)
        set(value) = prefs.edit().putBoolean("show_level", value).apply()

    var showZebra: Boolean
        get() = prefs.getBoolean("show_zebra", false)
        set(value) = prefs.edit().putBoolean("show_zebra", value).apply()

    var saveRawDng: Boolean
        get() = prefs.getBoolean("save_raw_dng", false)
        set(value) = prefs.edit().putBoolean("save_raw_dng", value).apply()

    var jpegQuality: Int
        get() = prefs.getInt("jpeg_quality", 100).coerceIn(80, 100)
        set(value) = prefs.edit().putInt("jpeg_quality", value.coerceIn(80, 100)).apply()

    var watermarkEnabled: Boolean
        get() = prefs.getBoolean("watermark_enabled", false)
        set(value) = prefs.edit().putBoolean("watermark_enabled", value).apply()

    var mirrorSelfie: Boolean
        get() = prefs.getBoolean("mirror_selfie", true)
        set(value) = prefs.edit().putBoolean("mirror_selfie", value).apply()

    var hapticsEnabled: Boolean
        get() = prefs.getBoolean("haptics_enabled", true)
        set(value) = prefs.edit().putBoolean("haptics_enabled", value).apply()

    var volumeKeyShutter: Boolean
        get() = prefs.getBoolean("volume_key_shutter", true)
        set(value) = prefs.edit().putBoolean("volume_key_shutter", value).apply()

    var lookId: String
        get() = prefs.getString("look_id", "natural") ?: "natural"
        set(value) = prefs.edit().putString("look_id", value).apply()

    var lookIntensity: Float
        get() = prefs.getFloat("look_intensity", 0.85f).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat("look_intensity", value.coerceIn(0f, 1f)).apply()

    var videoResolution: VideoResolution
        get() = runCatching {
            VideoResolution.valueOf(
                prefs.getString("video_resolution", VideoResolution.UHD_4K.name) ?: VideoResolution.UHD_4K.name
            )
        }.getOrDefault(VideoResolution.UHD_4K)
        set(value) = prefs.edit().putString("video_resolution", value.name).apply()

    var videoFps: Int
        get() = prefs.getInt("video_fps", 30)
        set(value) = prefs.edit().putInt("video_fps", value).apply()

    var aiEnhanceLevel: String
        get() = prefs.getString("ai_enhance_level", "AUTO") ?: "AUTO"
        set(value) = prefs.edit().putString("ai_enhance_level", value).apply()

    var aspectRatio: String
        get() = prefs.getString("aspect_ratio", "4:3") ?: "4:3"
        set(value) = prefs.edit().putString("aspect_ratio", value).apply()

    var honorCompatMode: Boolean
        get() = prefs.getBoolean("honor_compat_mode", true)
        set(value) = prefs.edit().putBoolean("honor_compat_mode", value).apply()
}
