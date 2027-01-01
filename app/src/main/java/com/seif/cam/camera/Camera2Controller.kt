package com.seif.cam.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.RggbChannelVector
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Range
import android.util.Size
import android.view.Surface
import android.view.TextureView
import com.seif.cam.model.CameraLensInfo
import com.seif.cam.model.FlashMode
import com.seif.cam.model.ManualSettings
import com.seif.cam.model.ShotMetadata
import com.seif.cam.model.VideoResolution
import com.seif.cam.model.WhiteBalancePreset
import java.io.File
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.pow

class Camera2Controller(
    private val context: Context,
    private val onError: (String) -> Unit,
    private val onLiveExposureUpdated: (iso: Int?, shutterNs: Long?) -> Unit
) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var backgroundThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewRequestBuilder: CaptureRequest.Builder? = null
    private var textureView: TextureView? = null
    private var previewSize: Size = Size(1920, 1440)

    private var jpegReader: ImageReader? = null
    private var rawReader: ImageReader? = null
    private var mediaRecorder: MediaRecorder? = null
    private var currentVideoFile: File? = null

    private var currentLens: CameraLensInfo? = null
    private var currentZoom: Float = 1f
    private var currentFlash: FlashMode = FlashMode.OFF
    private var currentManual: ManualSettings = ManualSettings()
    private var isProMode: Boolean = false
    private var isVideoMode: Boolean = false
    private var isRecording: Boolean = false
    private var enableRawStream: Boolean = false
    @Volatile
    private var deviceOrientationDeg: Int = 0

    fun setDeviceOrientation(degrees: Int) {
        // Normalize to 0, 90, 180, 270
        deviceOrientationDeg = ((degrees + 45) / 90 * 90) % 360
    }

    private fun computeJpegOrientation(lens: CameraLensInfo): Int {
        val dev = deviceOrientationDeg
        return if (lens.isFront) {
            (lens.sensorOrientation - dev + 360) % 360
        } else {
            (lens.sensorOrientation + dev) % 360
        }
    }

    private var lastCaptureResult: TotalCaptureResult? = null
    private var pendingRawImage: Image? = null
    private var pendingJpegCallback: ((ByteArray, ShotMetadata) -> Unit)? = null
    private var pendingRawStreamFactory: (() -> OutputStream?)? = null
    private var burstFrames = mutableListOf<ByteArray>()
    private var burstTargetCount = 0
    private var burstCallback: ((List<ByteArray>, ShotMetadata) -> Unit)? = null
    private var lastLiveReportMs = 0L

    fun startBackgroundThread() {
        if (backgroundThread != null) return
        backgroundThread = HandlerThread("SeifCamBackground").also {
            it.start()
            backgroundHandler = Handler(it.looper)
        }
    }

    fun stopBackgroundThread() {
        backgroundThread?.quitSafely()
        runCatching { backgroundThread?.join(500) }
        backgroundThread = null
        backgroundHandler = null
    }

    @SuppressLint("MissingPermission")
    fun openCamera(
        textureView: TextureView,
        lens: CameraLensInfo,
        isProMode: Boolean,
        isVideoMode: Boolean,
        enableRaw: Boolean,
        flashMode: FlashMode,
        manualSettings: ManualSettings,
        zoom: Float
    ) {
        this.textureView = textureView
        this.currentLens = lens
        this.isProMode = isProMode
        this.isVideoMode = isVideoMode
        this.enableRawStream = enableRaw && lens.supportsRaw && !isVideoMode
        this.currentFlash = flashMode
        this.currentManual = manualSettings
        this.currentZoom = zoom.coerceIn(1f, lens.maxZoom)

        startBackgroundThread()
        closeCamera()

        if (!textureView.isAvailable) return

        val chars = runCatching { cameraManager.getCameraCharacteristics(lens.cameraId) }.getOrNull() ?: return
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return

        val previewSizes = map.getOutputSizes(SurfaceTexture::class.java)?.toList().orEmpty()
        previewSize = chooseOptimalPreviewSize(previewSizes, textureView.width, textureView.height, isVideoMode)
        configureTextureTransform(textureView.width, textureView.height)

        runCatching {
            cameraManager.openCamera(lens.cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    createPreviewSession()
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    cameraDevice = null
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    cameraDevice = null
                    onError("Camera2 error code: $error")
                }
            }, backgroundHandler)
        }.onFailure {
            onError(it.message ?: "Unable to open camera")
        }
    }

    fun closeCamera() {
        runCatching {
            if (isRecording) {
                mediaRecorder?.stop()
                isRecording = false
            }
        }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { jpegReader?.close() }
        jpegReader = null
        runCatching { rawReader?.close() }
        rawReader = null
        runCatching { pendingRawImage?.close() }
        pendingRawImage = null
    }

    private fun createPreviewSession() {
        val device = cameraDevice ?: return
        val lens = currentLens ?: return
        val tv = textureView ?: return
        val surfaceTexture = tv.surfaceTexture ?: return

        surfaceTexture.setDefaultBufferSize(previewSize.width, previewSize.height)
        val previewSurface = Surface(surfaceTexture)

        val targets = mutableListOf(previewSurface)

        if (!isVideoMode) {
            val jpegSize = lens.maxJpegSize
            jpegReader?.close()
            jpegReader = ImageReader.newInstance(jpegSize.width, jpegSize.height, ImageFormat.JPEG, 4).apply {
                setOnImageAvailableListener({ reader ->
                    val img = reader.acquireNextImage() ?: return@setOnImageAvailableListener
                    val buffer = img.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    img.close()

                    if (burstTargetCount > 0) {
                        burstFrames.add(bytes)
                        if (burstFrames.size >= burstTargetCount) {
                            val collected = burstFrames.toList()
                            burstFrames.clear()
                            burstTargetCount = 0
                            val cb = burstCallback
                            burstCallback = null
                            cb?.invoke(collected, buildShotMetadata())
                        }
                    } else {
                        val cb = pendingJpegCallback
                        pendingJpegCallback = null
                        cb?.invoke(bytes, buildShotMetadata())
                    }
                }, backgroundHandler)
            }
            targets.add(jpegReader!!.surface)

            if (enableRawStream && lens.supportsRaw) {
                val chars = runCatching { cameraManager.getCameraCharacteristics(lens.cameraId) }.getOrNull()
                val rawSizes = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    ?.getOutputSizes(ImageFormat.RAW_SENSOR)
                val rawSize = rawSizes?.maxByOrNull { it.width.toLong() * it.height.toLong() }
                if (rawSize != null) {
                    rawReader?.close()
                    rawReader = ImageReader.newInstance(rawSize.width, rawSize.height, ImageFormat.RAW_SENSOR, 2).apply {
                        setOnImageAvailableListener({ reader ->
                            pendingRawImage?.close()
                            pendingRawImage = reader.acquireNextImage()
                        }, backgroundHandler)
                    }
                    targets.add(rawReader!!.surface)
                }
            }
        }

        val template = if (isVideoMode) CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW
        runCatching {
            previewRequestBuilder = device.createCaptureRequest(template).apply {
                addTarget(previewSurface)
            }
            applyParametersToBuilder(previewRequestBuilder!!)

            @Suppress("DEPRECATION")
            device.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    if (cameraDevice == null) return
                    captureSession = session
                    updateRepeatingRequest()
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    onError("Failed to configure camera session")
                }
            }, backgroundHandler)
        }.onFailure {
            onError(it.message ?: "Session creation failed")
        }
    }

    private fun updateRepeatingRequest() {
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        applyParametersToBuilder(builder)
        runCatching {
            session.setRepeatingRequest(builder.build(), captureCallback, backgroundHandler)
        }
    }

    private val captureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            lastCaptureResult = result
            val now = System.currentTimeMillis()
            if (now - lastLiveReportMs > 300L) {
                lastLiveReportMs = now
                val iso = result.get(CaptureResult.SENSOR_SENSITIVITY)
                val shutter = result.get(CaptureResult.SENSOR_EXPOSURE_TIME)
                onLiveExposureUpdated(iso, shutter)
            }
        }
    }

    fun updateSettings(
        manualSettings: ManualSettings = currentManual,
        flashMode: FlashMode = currentFlash,
        zoom: Float = currentZoom,
        isProMode: Boolean = this.isProMode
    ) {
        val lens = currentLens ?: return
        this.currentManual = manualSettings
        this.currentFlash = flashMode
        this.currentZoom = zoom.coerceIn(1f, lens.maxZoom)
        this.isProMode = isProMode
        updateRepeatingRequest()
    }

    fun triggerTapToFocus(normX: Float, normY: Float) {
        val lens = currentLens ?: return
        val chars = runCatching { cameraManager.getCameraCharacteristics(lens.cameraId) }.getOrNull() ?: return
        val activeRect = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return

        val boxW = (activeRect.width() * 0.14f).toInt()
        val boxH = (activeRect.height() * 0.14f).toInt()
        // Rotate normalized portrait tap into sensor coordinates
        val cx = (normY * activeRect.width()).toInt().coerceIn(boxW, activeRect.width() - boxW)
        val cy = ((1f - normX) * activeRect.height()).toInt().coerceIn(boxH, activeRect.height() - boxH)
        val rect = Rect(
            (cx - boxW / 2).coerceAtLeast(0),
            (cy - boxH / 2).coerceAtLeast(0),
            (cx + boxW / 2).coerceAtMost(activeRect.width()),
            (cy + boxH / 2).coerceAtMost(activeRect.height())
        )
        val metering = arrayOf(MeteringRectangle(rect, MeteringRectangle.METERING_WEIGHT_MAX))

        runCatching {
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, metering)
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, metering)
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
            session.capture(builder.build(), captureCallback, backgroundHandler)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
            session.setRepeatingRequest(builder.build(), captureCallback, backgroundHandler)
        }
    }

    private fun applyParametersToBuilder(builder: CaptureRequest.Builder) {
        val lens = currentLens ?: return
        val chars = runCatching { cameraManager.getCameraCharacteristics(lens.cameraId) }.getOrNull()

        builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)

        // OIS when available + EIS for smooth handheld Honor video
        if (lens.supportsOis) {
            builder.set(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
            )
        }
        if (isVideoMode && lens.supportsEis) {
            builder.set(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
            )
        }

        // Zoom
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, currentZoom)
        } else if (chars != null) {
            val active = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            if (active != null && currentZoom > 1f) {
                val cropW = (active.width() / currentZoom).toInt()
                val cropH = (active.height() / currentZoom).toInt()
                val left = (active.width() - cropW) / 2
                val top = (active.height() - cropH) / 2
                builder.set(CaptureRequest.SCALER_CROP_REGION, Rect(left, top, left + cropW, top + cropH))
            }
        }

        // AE / ISO / Shutter
        val manualExposureActive = isProMode && lens.supportsManualSensor &&
            (currentManual.iso != null || currentManual.shutterSpeedNs != null)

        if (manualExposureActive) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            val targetIso = (currentManual.iso ?: lastCaptureResult?.get(CaptureResult.SENSOR_SENSITIVITY) ?: 100)
                .coerceIn(lens.isoMin, lens.isoMax)
            val targetShutter = (currentManual.shutterSpeedNs ?: lastCaptureResult?.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 8_000_000L)
                .coerceIn(lens.exposureMinNs, lens.exposureMaxNs)
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, targetIso)
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, targetShutter)
        } else {
            val useTorch = currentFlash == FlashMode.TORCH && lens.hasFlash
            val aeMode = when {
                useTorch -> CaptureRequest.CONTROL_AE_MODE_ON
                currentFlash == FlashMode.ON && lens.hasFlash -> CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH
                currentFlash == FlashMode.AUTO && lens.hasFlash -> CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH
                else -> CaptureRequest.CONTROL_AE_MODE_ON
            }
            builder.set(CaptureRequest.CONTROL_AE_MODE, aeMode)
            builder.set(
                CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                currentManual.exposureCompIndex.coerceIn(lens.evMin, lens.evMax)
            )
        }

        builder.set(CaptureRequest.CONTROL_AE_LOCK, currentManual.aeAfLocked)
        builder.set(
            CaptureRequest.FLASH_MODE,
            if (currentFlash == FlashMode.TORCH && lens.hasFlash) CaptureRequest.FLASH_MODE_TORCH
            else CaptureRequest.FLASH_MODE_OFF
        )

        // Focus
        val manualFocus = if (isProMode && lens.minFocusDistance > 0f) currentManual.manualFocusDistance else null
        if (manualFocus != null) {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, manualFocus.coerceIn(0f, lens.minFocusDistance))
        } else {
            builder.set(
                CaptureRequest.CONTROL_AF_MODE,
                if (isVideoMode) CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                else CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            )
        }

        // White Balance
        if (isProMode && currentManual.whiteBalancePreset != WhiteBalancePreset.AUTO) {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
            builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
            builder.set(
                CaptureRequest.COLOR_CORRECTION_GAINS,
                kelvinToRggb(currentManual.whiteBalancePreset.kelvin)
            )
        } else {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
        }

        // Maximum ISP quality flags for sharp, clean, natural photos
        builder.set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY)
        builder.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY)
        builder.set(
            CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
            CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY
        )
        builder.set(CaptureRequest.HOT_PIXEL_MODE, CaptureRequest.HOT_PIXEL_MODE_HIGH_QUALITY)
        builder.set(CaptureRequest.TONEMAP_MODE, CaptureRequest.TONEMAP_MODE_HIGH_QUALITY)
    }

    fun capturePhoto(
        jpegQuality: Int,
        onJpegReady: (ByteArray, ShotMetadata) -> Unit,
        onRawStreamFactory: (() -> OutputStream?)? = null
    ) {
        val device = cameraDevice ?: return
        val session = captureSession ?: return
        val reader = jpegReader ?: return
        val lens = currentLens ?: return

        pendingJpegCallback = onJpegReady
        pendingRawStreamFactory = onRawStreamFactory

        val executeStillCapture: (Boolean) -> Unit = { restoreTorchOff ->
            runCatching {
                val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                    addTarget(reader.surface)
                    if (enableRawStream && rawReader != null && lens.supportsRaw) {
                        addTarget(rawReader!!.surface)
                    }
                    set(CaptureRequest.JPEG_QUALITY, jpegQuality.coerceIn(80, 100).toByte())
                    set(CaptureRequest.JPEG_ORIENTATION, computeJpegOrientation(lens))
                }
                applyParametersToBuilder(builder)
                if (restoreTorchOff || (currentFlash == FlashMode.ON && lens.hasFlash)) {
                    builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                }

                session.capture(builder.build(), object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult
                    ) {
                        lastCaptureResult = result
                        if (restoreTorchOff) {
                            updateRepeatingRequest()
                        }
                        val rawFactory = pendingRawStreamFactory
                        pendingRawStreamFactory = null
                        val rawImg = pendingRawImage
                        if (rawFactory != null && rawImg != null) {
                            runCatching {
                                val chars = cameraManager.getCameraCharacteristics(lens.cameraId)
                                val orient = computeJpegOrientation(lens)
                                rawFactory.invoke()?.use { out ->
                                    DngCreator(chars, result).use { creator ->
                                        val exifOrient = when (orient) {
                                            90 -> androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90
                                            180 -> androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180
                                            270 -> androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270
                                            else -> androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
                                        }
                                        creator.setOrientation(exifOrient)
                                        creator.writeImage(out, rawImg)
                                    }
                                }
                            }
                            rawImg.close()
                            pendingRawImage = null
                        }
                    }
                }, backgroundHandler)
            }.onFailure {
                if (restoreTorchOff) updateRepeatingRequest()
                pendingJpegCallback = null
                onError(it.message ?: "Capture failed")
            }
        }

        // Honor / MagicOS reliable flash: briefly ignite torch for ON mode so exposure settles, then capture
        if (currentFlash == FlashMode.ON && lens.hasFlash && previewRequestBuilder != null) {
            runCatching {
                val preBuilder = previewRequestBuilder!!
                preBuilder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                preBuilder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                session.setRepeatingRequest(preBuilder.build(), captureCallback, backgroundHandler)
            }
            backgroundHandler?.postDelayed({ executeStillCapture(true) }, 260L)
        } else {
            executeStillCapture(false)
        }
    }

    fun captureRawToStream(stream: OutputStream, onDone: (Boolean) -> Unit) {
        val lens = currentLens ?: return onDone(false)
        val rawImg = pendingRawImage ?: return onDone(false)
        val result = lastCaptureResult ?: return onDone(false)
        val ok = runCatching {
            val chars = cameraManager.getCameraCharacteristics(lens.cameraId)
            DngCreator(chars, result).use { creator ->
                creator.writeImage(stream, rawImg)
            }
            rawImg.close()
            pendingRawImage = null
            true
        }.getOrDefault(false)
        onDone(ok)
    }

    fun captureNightBurst(
        frameCount: Int = 3,
        jpegQuality: Int = 98,
        onComplete: (List<ByteArray>, ShotMetadata) -> Unit
    ) {
        val device = cameraDevice ?: return
        val session = captureSession ?: return
        val reader = jpegReader ?: return
        val lens = currentLens ?: return

        burstFrames.clear()
        burstTargetCount = frameCount.coerceIn(2, 4)
        burstCallback = onComplete

        val evOffsets = listOf(-1, 0, 1, 0)
        val requests = (0 until burstTargetCount).mapNotNull { idx ->
            runCatching {
                device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                    addTarget(reader.surface)
                    set(CaptureRequest.JPEG_QUALITY, jpegQuality.coerceIn(85, 100).toByte())
                    set(CaptureRequest.JPEG_ORIENTATION, computeJpegOrientation(lens))
                    applyParametersToBuilder(this)
                    if (lens.supportsManualSensor && currentManual.iso == null && currentManual.shutterSpeedNs == null) {
                        val evShift = evOffsets.getOrElse(idx) { 0 }
                        set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, evShift.coerceIn(lens.evMin, lens.evMax))
                    }
                    set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY)
                    set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY)
                }.build()
            }.getOrNull()
        }

        if (requests.isEmpty()) {
            burstTargetCount = 0
            burstCallback = null
            return
        }

        runCatching {
            session.captureBurst(requests, captureCallback, backgroundHandler)
        }.onFailure {
            burstTargetCount = 0
            burstCallback = null
            onError(it.message ?: "Night burst failed")
        }
    }

    fun startVideoRecording(
        outputFile: File,
        resolution: VideoResolution,
        fps: Int,
        onStarted: (Boolean) -> Unit
    ) {
        val device = cameraDevice ?: return onStarted(false)
        val lens = currentLens ?: return onStarted(false)
        val tv = textureView ?: return onStarted(false)
        val surfaceTexture = tv.surfaceTexture ?: return onStarted(false)

        val chosenSize = lens.supportedVideoSizes.firstOrNull {
            it.width == resolution.width && it.height == resolution.height
        } ?: lens.supportedVideoSizes.firstOrNull {
            it.width == 1920 && it.height == 1080
        } ?: lens.supportedVideoSizes.firstOrNull {
            it.width == 1280 && it.height == 720
        } ?: lens.supportedVideoSizes.firstOrNull() ?: Size(1920, 1080)

        currentVideoFile = outputFile

        runCatching {
            mediaRecorder?.release()
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(outputFile.absolutePath)
                setVideoEncodingBitRate(resolution.bitrateMbps * 1_000_000)
                setVideoFrameRate(fps.coerceIn(24, 60))
                setVideoSize(chosenSize.width, chosenSize.height)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(192_000)
                setAudioSamplingRate(48_000)
                setOrientationHint(computeJpegOrientation(lens))
                prepare()
            }

            surfaceTexture.setDefaultBufferSize(previewSize.width, previewSize.height)
            val previewSurface = Surface(surfaceTexture)
            val recorderSurface = mediaRecorder!!.surface

            previewRequestBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                addTarget(previewSurface)
                addTarget(recorderSurface)
                set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(fps.coerceIn(24, 60), fps.coerceIn(24, 60)))
                if (currentFlash == FlashMode.TORCH && lens.hasFlash) {
                    set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                }
                applyParametersToBuilder(this)
            }

            captureSession?.close()
            @Suppress("DEPRECATION")
            device.createCaptureSession(
                listOf(previewSurface, recorderSurface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        runCatching {
                            session.setRepeatingRequest(previewRequestBuilder!!.build(), captureCallback, backgroundHandler)
                            mediaRecorder?.start()
                            isRecording = true
                            onStarted(true)
                        }.onFailure {
                            onError(it.message ?: "Unable to start recording")
                            onStarted(false)
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        onError("Video session configuration failed")
                        onStarted(false)
                    }
                },
                backgroundHandler
            )
        }.onFailure {
            onError(it.message ?: "MediaRecorder setup failed")
            onStarted(false)
        }
    }

    fun stopVideoRecording(): File? {
        if (!isRecording) return null
        val file = currentVideoFile
        runCatching {
            mediaRecorder?.stop()
            mediaRecorder?.reset()
        }.onFailure {
            onError("Video too short or failed to save")
        }
        isRecording = false
        createPreviewSession()
        return file
    }

    private fun buildShotMetadata(): ShotMetadata {
        val lens = currentLens
        val res = lastCaptureResult
        return ShotMetadata(
            iso = currentManual.iso ?: res?.get(CaptureResult.SENSOR_SENSITIVITY),
            shutterSpeedNs = currentManual.shutterSpeedNs ?: res?.get(CaptureResult.SENSOR_EXPOSURE_TIME),
            aperture = lens?.aperture ?: 1.9f,
            focalLengthMm = lens?.focalLengthMm ?: 24f,
            lookName = "Natural",
            deviceModel = "${Build.MANUFACTURER.uppercase()} ${Build.MODEL}"
        )
    }

    private fun chooseOptimalPreviewSize(
        choices: List<Size>,
        viewWidth: Int,
        viewHeight: Int,
        preferWide: Boolean
    ): Size {
        if (choices.isEmpty()) return Size(1920, 1080)
        val targetRatio = if (preferWide) 16f / 9f else 4f / 3f
        val matching = choices.filter {
            val r = max(it.width, it.height).toFloat() / min(it.width, it.height).coerceAtLeast(1).toFloat()
            kotlin.math.abs(r - targetRatio) < 0.12f
        }
        val pool = matching.ifEmpty { choices }
        val maxPixels = 1920 * 1440
        return pool.filter { it.width * it.height <= maxPixels }
            .maxByOrNull { it.width * it.height }
            ?: pool.minByOrNull { kotlin.math.abs(it.width - viewWidth) }
            ?: choices.first()
    }

    private fun configureTextureTransform(viewWidth: Int, viewHeight: Int) {
        val tv = textureView ?: return
        if (viewWidth == 0 || viewHeight == 0) return
        val matrix = Matrix()
        val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
        val bufferRect = RectF(0f, 0f, previewSize.height.toFloat(), previewSize.width.toFloat())
        val centerX = viewRect.centerX()
        val centerY = viewRect.centerY()
        bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
        val scale = max(
            viewHeight.toFloat() / previewSize.width.toFloat(),
            viewWidth.toFloat() / previewSize.height.toFloat()
        )
        matrix.postScale(scale, scale, centerX, centerY)
        tv.setTransform(matrix)
    }

    private fun kelvinToRggb(kelvin: Int): RggbChannelVector {
        // Practical white balance gain curve approximation for Camera2 manual Kelvin control
        val temp = kelvin.coerceIn(2200, 9000) / 100.0
        val r = if (temp <= 66) 255.0 else 329.698727446 * (temp - 60.0).pow(-0.1332047592)
        val g = if (temp <= 66) {
            99.4708025861 * kotlin.math.ln(temp) - 161.1195681661
        } else {
            288.1221695283 * (temp - 60.0).pow(-0.0755148492)
        }
        val b = when {
            temp >= 66 -> 255.0
            temp <= 19 -> 0.0
            else -> 138.5177312231 * kotlin.math.ln(temp - 10.0) - 305.0447927307
        }
        val rf = (r.coerceIn(1.0, 255.0) / g.coerceIn(1.0, 255.0)).toFloat().coerceIn(0.8f, 3.0f)
        val bf = (b.coerceIn(1.0, 255.0) / g.coerceIn(1.0, 255.0)).toFloat().coerceIn(0.8f, 3.0f)
        // Warm presets boost red gain slightly and lower blue gain
        return RggbChannelVector(rf * 1.15f, 1.0f, 1.0f, (2.0f - bf).coerceIn(0.8f, 2.8f))
    }

    private fun min(a: Int, b: Int): Int = if (a < b) a else b
}
