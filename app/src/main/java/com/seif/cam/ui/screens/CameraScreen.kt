package com.seif.cam.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.content.Intent
import android.net.Uri
import android.view.OrientationEventListener
import android.view.TextureView
import android.view.View
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.graphicsLayer
import com.seif.cam.camera.AiEnhanceLevel
import com.seif.cam.camera.AiImageEnhancer
import com.seif.cam.camera.Camera2Controller
import com.seif.cam.camera.ColorLooks
import com.seif.cam.camera.HistogramAnalyzer
import com.seif.cam.camera.HorizonLevelMonitor
import com.seif.cam.camera.ImageProcessor
import com.seif.cam.data.MediaStoreRepository
import com.seif.cam.data.SeifCamSettings
import com.seif.cam.model.CameraLensInfo
import com.seif.cam.model.CameraMode
import com.seif.cam.model.FlashMode
import com.seif.cam.model.HudState
import com.seif.cam.model.ManualSettings
import com.seif.cam.model.ProParameter
import com.seif.cam.model.TimerMode
import com.seif.cam.ui.components.CompositionGridOverlay
import com.seif.cam.ui.components.CountdownOverlay
import com.seif.cam.ui.components.FocusReticleOverlay
import com.seif.cam.ui.components.HorizonLevelOverlay
import com.seif.cam.ui.components.LiveExposureBadge
import com.seif.cam.ui.components.LiveHistogramWidget
import com.seif.cam.ui.components.LookSelectorStrip
import com.seif.cam.ui.components.ProControlsBar
import com.seif.cam.ui.components.RecordingIndicator
import com.seif.cam.ui.components.ZebraWarningPill
import com.seif.cam.ui.theme.AmoledBlack
import com.seif.cam.ui.theme.LeicaAmber
import com.seif.cam.ui.theme.RecordRed
import com.seif.cam.ui.theme.SeifTeal
import com.seif.cam.ui.theme.SurfaceDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream

@Composable
fun CameraScreen(
    lenses: List<CameraLensInfo>,
    settings: SeifCamSettings,
    repo: MediaStoreRepository,
    volumeShutterTrigger: Int,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val backLenses = remember(lenses) { lenses.filter { !it.isFront } }
    val frontLens = remember(lenses) { lenses.firstOrNull { it.isFront } }

    var activeLens by remember(lenses) {
        mutableStateOf(
            backLenses.firstOrNull { it.displayName == "1x" } ?: backLenses.firstOrNull() ?: lenses.firstOrNull()
        )
    }

    var mode by remember { mutableStateOf(CameraMode.PHOTO) }
    var flashMode by remember { mutableStateOf(FlashMode.OFF) }
    var timerMode by remember { mutableStateOf(TimerMode.OFF) }
    var manual by remember { mutableStateOf(ManualSettings()) }
    var selectedProParam by remember { mutableStateOf<ProParameter?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var showLooks by remember { mutableStateOf(false) }
    var activeLook by remember { mutableStateOf(ColorLooks.byId(settings.lookId)) }
    var lookIntensity by remember { mutableFloatStateOf(settings.lookIntensity) }
    var rawEnabled by remember { mutableStateOf(settings.saveRawDng) }
    var aiLevel by remember {
        mutableStateOf(
            runCatching { AiEnhanceLevel.valueOf(settings.aiEnhanceLevel) }.getOrDefault(AiEnhanceLevel.AUTO)
        )
    }

    var isCapturing by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var recordDurationSec by remember { mutableLongStateOf(0L) }
    var countdownSec by remember { mutableIntStateOf(0) }
    var shutterFlash by remember { mutableStateOf(false) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }

    var liveIso by remember { mutableStateOf<Int?>(null) }
    var liveShutterNs by remember { mutableStateOf<Long?>(null) }
    var hudState by remember { mutableStateOf(HudState()) }
    var lastThumb by remember { mutableStateOf<Bitmap?>(null) }
    var lastSavedUri by remember { mutableStateOf<Uri?>(null) }
    var lastSavedIsVideo by remember { mutableStateOf(false) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    val controller = remember {
        Camera2Controller(
            context = context,
            onError = { msg ->
                scope.launch(Dispatchers.Main) {
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            onLiveExposureUpdated = { iso, shutterNs ->
                liveIso = iso
                liveShutterNs = shutterNs
            }
        )
    }

    fun triggerHaptic() {
        if (!settings.hapticsEnabled) return
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as Vibrator
            }
            vib.vibrate(VibrationEffect.createOneShot(22, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    fun refreshLastThumb() {
        scope.launch {
            val latest = repo.loadRecentMedia(1).firstOrNull()
            if (latest != null) {
                lastSavedUri = latest.uri
                lastSavedIsVideo = latest.isVideo
            }
            if (latest != null && !latest.isVideo) {
                lastThumb = withContext(Dispatchers.IO) {
                    runCatching {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                        context.contentResolver.openInputStream(latest.uri)?.use {
                            BitmapFactory.decodeStream(it, null, opts)
                        }
                    }.getOrNull()
                }
            }
        }
    }

    fun applyLiveLookFilter(tv: TextureView?) {
        tv ?: return
        if (activeLook.id == "natural" || lookIntensity <= 0.01f) {
            tv.setLayerType(View.LAYER_TYPE_NONE, null)
        } else {
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(activeLook.toBlendedMatrix(lookIntensity))
            }
            tv.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
        }
    }

    fun reopenCamera() {
        val tv = textureViewRef ?: return
        val lens = activeLens ?: return
        if (!tv.isAvailable) return
        controller.openCamera(
            textureView = tv,
            lens = lens,
            isProMode = mode == CameraMode.PRO,
            isVideoMode = mode == CameraMode.VIDEO,
            enableRaw = rawEnabled && mode != CameraMode.VIDEO,
            flashMode = flashMode,
            manualSettings = manual,
            zoom = zoom
        )
    }

    fun performCapture() {
        if (isCapturing) return
        val lens = activeLens ?: return

        if (mode == CameraMode.VIDEO) {
            triggerHaptic()
            if (isRecording) {
                val file = controller.stopVideoRecording()
                isRecording = false
                if (file != null) {
                    scope.launch {
                        val uri = repo.publishVideoToGallery(file)
                        if (uri != null) {
                            Toast.makeText(context, "تم حفظ الفيديو في DCIM/Camera", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            } else {
                val dest = repo.createVideoDestinationFile()
                controller.startVideoRecording(
                    outputFile = dest,
                    resolution = settings.videoResolution,
                    fps = settings.videoFps
                ) { ok ->
                    scope.launch(Dispatchers.Main) {
                        isRecording = ok
                        recordDurationSec = 0L
                    }
                }
            }
            return
        }

        scope.launch {
            if (timerMode.seconds > 0) {
                for (s in timerMode.seconds downTo 1) {
                    countdownSec = s
                    triggerHaptic()
                    delay(1000L)
                }
                countdownSec = 0
            }

            isCapturing = true
            shutterFlash = true
            triggerHaptic()
            delay(65L)
            shutterFlash = false

            if (mode == CameraMode.NIGHT) {
                controller.captureNightBurst(frameCount = 3, jpegQuality = settings.jpegQuality) { frames, meta ->
                    scope.launch {
                        val merged = ImageProcessor.mergeNightFrames(frames, settings.jpegQuality)
                        val hwMax = (lens.maxZoom).coerceAtLeast(1f)
                        val extraCrop = (zoom / hwMax).coerceAtLeast(1f)
                        val aiEnhanced = AiImageEnhancer.enhanceAndCrop(
                            jpegBytes = merged,
                            extraDigitalCropFactor = extraCrop,
                            enhanceLevel = aiLevel,
                            jpegQuality = settings.jpegQuality
                        )
                        val processed = ImageProcessor.processJpeg(
                            rawJpegBytes = aiEnhanced,
                            look = activeLook,
                            lookIntensity = lookIntensity,
                            mirrorHorizontal = lens.isFront && settings.mirrorSelfie,
                            watermarkEnabled = settings.watermarkEnabled,
                            metadata = meta.copy(lookName = activeLook.name),
                            jpegQuality = settings.jpegQuality
                        )
                        repo.saveJpegBytes(processed, prefix = "SEIF_NIGHT")
                        refreshLastThumb()
                        isCapturing = false
                        Toast.makeText(context, "تم دمج وحفظ الصورة الليلية", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                val rawStream = if (rawEnabled && lens.supportsRaw) {
                    repo.openRawOutputStream()?.second
                } else null
                val rawFactory: (() -> OutputStream?)? = rawStream?.let { s -> { s } }

                controller.capturePhoto(
                    jpegQuality = settings.jpegQuality,
                    onJpegReady = { rawJpeg, meta ->
                        scope.launch {
                            val hwMax = (lens.maxZoom).coerceAtLeast(1f)
                            val extraCrop = (zoom / hwMax).coerceAtLeast(1f)
                            val aiEnhanced = AiImageEnhancer.enhanceAndCrop(
                                jpegBytes = rawJpeg,
                                extraDigitalCropFactor = extraCrop,
                                enhanceLevel = aiLevel,
                                jpegQuality = settings.jpegQuality
                            )
                            val processed = ImageProcessor.processJpeg(
                                rawJpegBytes = aiEnhanced,
                                look = activeLook,
                                lookIntensity = lookIntensity,
                                mirrorHorizontal = lens.isFront && settings.mirrorSelfie,
                                watermarkEnabled = settings.watermarkEnabled,
                                metadata = meta.copy(lookName = activeLook.name),
                                jpegQuality = settings.jpegQuality
                            )
                            repo.saveJpegBytes(processed, prefix = if (mode == CameraMode.PRO) "SEIF_PRO" else "SEIF")
                            refreshLastThumb()
                            isCapturing = false
                        }
                    },
                    onRawStreamFactory = rawFactory
                )
            }
        }
    }

    // Load last thumbnail initially
    LaunchedEffect(Unit) { refreshLastThumb() }

    // Apply live filter matrix to TextureView
    LaunchedEffect(activeLook, lookIntensity, textureViewRef) {
        applyLiveLookFilter(textureViewRef)
    }

    // Reopen camera when lens, mode, or RAW changes
    LaunchedEffect(activeLens, mode, rawEnabled) {
        reopenCamera()
    }

    // Push live parameter updates without recreating session
    LaunchedEffect(manual, flashMode, zoom) {
        controller.updateSettings(
            manualSettings = manual,
            flashMode = flashMode,
            zoom = zoom.coerceAtMost(activeLens?.maxZoom ?: 8f),
            isProMode = mode == CameraMode.PRO
        )
    }

    // Volume shutter trigger
    LaunchedEffect(volumeShutterTrigger) {
        if (volumeShutterTrigger > 0 && settings.volumeKeyShutter) {
            performCapture()
        }
    }

    // Recording elapsed timer
    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(1000L)
            recordDurationSec++
        }
    }

    // Live Histogram polling off main thread
    LaunchedEffect(settings.showHistogram, settings.showZebra, textureViewRef) {
        while (settings.showHistogram || settings.showZebra) {
            val tv = textureViewRef
            if (tv != null && tv.isAvailable) {
                val sample = runCatching { tv.getBitmap(96, 54) }.getOrNull()
                if (sample != null) {
                    val (bins, overPct) = withContext(Dispatchers.Default) {
                        val res = HistogramAnalyzer.compute(sample, 32)
                        sample.recycle()
                        res
                    }
                    hudState = hudState.copy(histogram = bins, overexposedPercent = overPct)
                }
            }
            delay(280L)
        }
    }

    // Auto-clear focus reticle after 2.2s
    LaunchedEffect(focusPoint) {
        if (focusPoint != null && !manual.aeAfLocked) {
            delay(2200L)
            focusPoint = null
        }
    }

    // Physical device orientation listener for true portrait & landscape capture
    DisposableEffect(Unit) {
        val orientationListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation != ORIENTATION_UNKNOWN) {
                    controller.setDeviceOrientation(orientation)
                }
            }
        }
        orientationListener.enable()
        onDispose {
            orientationListener.disable()
        }
    }

    // Horizon Level sensor lifecycle
    DisposableEffect(settings.showLevel) {
        val monitor = HorizonLevelMonitor(context) { deg, isLevel ->
            hudState = hudState.copy(rollDegrees = deg, isLevel = isLevel)
        }
        if (settings.showLevel) monitor.start()
        onDispose {
            monitor.stop()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            controller.closeCamera()
            controller.stopBackgroundThread()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // TOP BAR
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AmoledBlack)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    flashMode = when (flashMode) {
                        FlashMode.OFF -> FlashMode.AUTO
                        FlashMode.AUTO -> FlashMode.ON
                        FlashMode.ON -> FlashMode.TORCH
                        FlashMode.TORCH -> FlashMode.OFF
                    }
                }) {
                    val (icon, tint) = when (flashMode) {
                        FlashMode.OFF -> Icons.Default.FlashOff to Color.White.copy(alpha = 0.72f)
                        FlashMode.AUTO -> Icons.Default.FlashAuto to SeifTeal
                        FlashMode.ON -> Icons.Default.FlashOn to LeicaAmber
                        FlashMode.TORCH -> Icons.Default.FlashlightOn to LeicaAmber
                    }
                    Icon(icon, contentDescription = "Flash", tint = tint)
                }

                // RAW Badge toggle (only if lens supports RAW)
                if (activeLens?.supportsRaw == true && mode != CameraMode.VIDEO) {
                    Text(
                        text = if (rawEnabled) "RAW+JPG" else "JPG",
                        color = if (rawEnabled) AmoledBlack else Color.White.copy(alpha = 0.8f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (rawEnabled) SeifTeal else Color.White.copy(alpha = 0.12f))
                            .clickable {
                                rawEnabled = !rawEnabled
                                settings.saveRawDng = rawEnabled
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                } else {
                    Text(
                        text = "SEIF CAM",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    )
                }

                IconButton(onClick = {
                    timerMode = when (timerMode) {
                        TimerMode.OFF -> TimerMode.THREE
                        TimerMode.THREE -> TimerMode.FIVE
                        TimerMode.FIVE -> TimerMode.TEN
                        TimerMode.TEN -> TimerMode.OFF
                    }
                }) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = "Timer",
                            tint = if (timerMode != TimerMode.OFF) SeifTeal else Color.White.copy(alpha = 0.72f)
                        )
                        if (timerMode != TimerMode.OFF) {
                            Text(
                                text = "${timerMode.seconds}",
                                color = SeifTeal,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .background(AmoledBlack, CircleShape)
                                    .padding(horizontal = 2.dp)
                            )
                        }
                    }
                }

                Text(
                    text = aiLevel.label,
                    color = when (aiLevel) {
                        AiEnhanceLevel.PRO -> AmoledBlack
                        AiEnhanceLevel.AUTO -> AmoledBlack
                        AiEnhanceLevel.OFF -> Color.White.copy(alpha = 0.72f)
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            when (aiLevel) {
                                AiEnhanceLevel.PRO -> LeicaAmber
                                AiEnhanceLevel.AUTO -> SeifTeal
                                AiEnhanceLevel.OFF -> Color.White.copy(alpha = 0.12f)
                            }
                        )
                        .clickable {
                            aiLevel = when (aiLevel) {
                                AiEnhanceLevel.OFF -> AiEnhanceLevel.AUTO
                                AiEnhanceLevel.AUTO -> AiEnhanceLevel.PRO
                                AiEnhanceLevel.PRO -> AiEnhanceLevel.OFF
                            }
                            settings.aiEnhanceLevel = aiLevel.name
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                )

                IconButton(onClick = { showLooks = !showLooks }) {
                    Icon(
                        Icons.Default.FilterVintage,
                        contentDescription = "Looks",
                        tint = if (showLooks || activeLook.id != "natural") LeicaAmber else Color.White.copy(alpha = 0.72f)
                    )
                }

                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White.copy(alpha = 0.82f))
                }
            }

            // VIEWFINDER
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black)
                    .pointerInput(activeLens) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (zoomChange != 1f) {
                                zoom = (zoom * zoomChange).coerceIn(1f, 100f)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { offset ->
                                focusPoint = offset
                                val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                controller.triggerTapToFocus(nx, ny)
                            },
                            onLongPress = { offset ->
                                focusPoint = offset
                                manual = manual.copy(aeAfLocked = !manual.aeAfLocked)
                                triggerHaptic()
                            }
                        )
                    }
            ) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).also { tv ->
                            textureViewRef = tv
                            tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, w: Int, h: Int) {
                                    reopenCamera()
                                    applyLiveLookFilter(tv)
                                }

                                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, w: Int, h: Int) = Unit
                                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
                                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val hwMax = (activeLens?.maxZoom ?: 8f).coerceAtLeast(1f)
                            val extra = (zoom / hwMax).coerceIn(1f, 20f)
                            scaleX = extra
                            scaleY = extra
                        }
                )

                CompositionGridOverlay(gridType = settings.gridType)

                if (settings.showLevel) {
                    HorizonLevelOverlay(rollDegrees = hudState.rollDegrees, isLevel = hudState.isLevel)
                }

                FocusReticleOverlay(tapPoint = focusPoint, isLocked = manual.aeAfLocked)

                // Top-left live exposure telemetry
                LiveExposureBadge(
                    iso = manual.iso ?: liveIso,
                    shutterNs = manual.shutterSpeedNs ?: liveShutterNs,
                    lookName = activeLook.name,
                    isRaw = rawEnabled && activeLens?.supportsRaw == true,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                )

                // Top-right Live Histogram
                if (settings.showHistogram) {
                    LiveHistogramWidget(
                        bins = hudState.histogram,
                        overexposedPercent = hudState.overexposedPercent,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                    )
                }

                if (settings.showZebra) {
                    ZebraWarningPill(
                        overexposedPercent = hudState.overexposedPercent,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 52.dp)
                    )
                }

                if (isRecording) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    ) {
                        RecordingIndicator(
                            durationSec = recordDurationSec,
                            resolutionLabel = settings.videoResolution.label,
                            fps = settings.videoFps
                        )
                    }
                }

                // Zoom target mini-indicator when >= 10x
                if (zoom >= 10f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 10.dp, top = 42.dp)
                            .size(width = 56.dp, height = 74.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val boxScale = (1f / (zoom / 5f)).coerceIn(0.14f, 0.72f)
                        Box(
                            modifier = Modifier
                                .size(width = (56 * boxScale).dp, height = (74 * boxScale).dp)
                                .border(1.5.dp, LeicaAmber, RoundedCornerShape(2.dp))
                        )
                        Text(
                            text = "${zoom.toInt()}x",
                            color = LeicaAmber,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 2.dp)
                        )
                    }
                }

                // Hybrid Lens & 1x–100x Zoom Presets Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (activeLens?.isFront == false && activeLens?.displayName == "1x") {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.Black.copy(alpha = 0.48f))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(1f, 2f, 5f, 10f, 30f, 100f).forEach { zPreset ->
                                val active = kotlin.math.abs(zoom - zPreset) < (if (zPreset >= 10f) 4f else 0.4f)
                                Text(
                                    text = "${zPreset.toInt()}x",
                                    color = if (active) AmoledBlack else Color.White.copy(alpha = 0.85f),
                                    fontSize = 9.sp,
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            when {
                                                active && zPreset >= 30f -> LeicaAmber
                                                active -> SeifTeal
                                                else -> Color.Transparent
                                            }
                                        )
                                        .clickable { zoom = zPreset }
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.56f))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeLens?.isFront == false && backLenses.size >= 2) {
                            backLenses.forEach { lens ->
                                val selected = lens.cameraId == activeLens?.cameraId
                                Text(
                                    text = if (selected && zoom > 1.05f) {
                                        if (zoom >= 10f) "${zoom.toInt()}x" else String.format("%.1fx", zoom)
                                    } else lens.displayName,
                                    color = if (selected) AmoledBlack else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) SeifTeal else Color.Transparent)
                                        .clickable {
                                            zoom = 1f
                                            activeLens = lens
                                        }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        } else {
                            Text(
                                text = if (zoom >= 10f) "${zoom.toInt()}x" else String.format("%.1fx", zoom),
                                color = SeifTeal,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .clickable { zoom = if (zoom < 1.8f) 2f else 1f }
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Shutter flash animation
                androidx.compose.animation.AnimatedVisibility(
                    visible = shutterFlash,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.65f))
                    )
                }

                CountdownOverlay(secondsLeft = countdownSec)
            }

            // LOOKS CAROUSEL
            AnimatedVisibility(visible = showLooks) {
                LookSelectorStrip(
                    selectedLook = activeLook,
                    intensity = lookIntensity,
                    onLookSelected = {
                        activeLook = it
                        settings.lookId = it.id
                    },
                    onIntensityChanged = {
                        lookIntensity = it
                        settings.lookIntensity = it
                    }
                )
            }

            // PRO CONTROLS BAR
            AnimatedVisibility(visible = mode == CameraMode.PRO) {
                ProControlsBar(
                    lens = activeLens,
                    manual = manual,
                    selectedParam = selectedProParam,
                    onSelectParam = { selectedProParam = it },
                    onManualChange = { manual = it }
                )
            }

            // MODE SWITCHER
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AmoledBlack)
                    .padding(top = 10.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraMode.entries.forEach { m ->
                    val selected = m == mode
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isRecording) { mode = m }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = m.label,
                            color = when {
                                selected && m == CameraMode.VIDEO -> RecordRed
                                selected -> SeifTeal
                                else -> Color.White.copy(alpha = 0.52f)
                            },
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                            letterSpacing = 1.sp
                        )
                        if (selected) {
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(if (m == CameraMode.VIDEO) RecordRed else SeifTeal)
                            )
                        }
                    }
                }
            }

            // BOTTOM SHUTTER DOCK
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AmoledBlack)
                    .padding(horizontal = 32.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery Thumbnail
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceDark)
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                        .clickable {
                            val uri = lastSavedUri
                            if (uri != null) {
                                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, if (lastSavedIsVideo) "video/*" else "image/*")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                val opened = runCatching { context.startActivity(viewIntent) }.isSuccess
                                if (!opened) onOpenGallery()
                            } else {
                                onOpenGallery()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (lastThumb != null) {
                        Image(
                            bitmap = lastThumb!!.asImageBitmap(),
                            contentDescription = "Gallery",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text("IMG", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp)
                    }
                }

                // Shutter Button
                val innerSize by animateDpAsState(
                    targetValue = when {
                        isRecording -> 28.dp
                        isCapturing -> 52.dp
                        else -> 62.dp
                    },
                    label = "shutterInner"
                )
                val innerShape = if (isRecording) RoundedCornerShape(6.dp) else CircleShape
                val ringColor = when (mode) {
                    CameraMode.VIDEO -> RecordRed
                    CameraMode.PRO -> LeicaAmber
                    CameraMode.NIGHT -> SeifTeal
                    CameraMode.PHOTO -> Color.White
                }

                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .border(3.dp, ringColor, CircleShape)
                        .clickable(enabled = !isCapturing) { performCapture() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            color = SeifTeal,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(34.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(innerSize)
                                .clip(innerShape)
                                .background(
                                    if (mode == CameraMode.VIDEO) RecordRed else Color.White
                                )
                        )
                    }
                }

                // Switch Front / Back Camera
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(SurfaceDark)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .clickable(enabled = !isRecording) {
                            zoom = 1f
                            activeLens = if (activeLens?.isFront == true) {
                                backLenses.firstOrNull { it.displayName == "1x" } ?: backLenses.firstOrNull()
                            } else {
                                frontLens ?: backLenses.firstOrNull()
                            }
                            triggerHaptic()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Cameraswitch, contentDescription = "Switch Camera", tint = Color.White)
                }
            }
        }
    }
}
