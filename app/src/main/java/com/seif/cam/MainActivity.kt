package com.seif.cam

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.seif.cam.camera.CameraCapabilitiesProbe
import com.seif.cam.data.MediaStoreRepository
import com.seif.cam.data.SeifCamSettings
import com.seif.cam.model.AppScreen
import com.seif.cam.ui.screens.CameraScreen
import com.seif.cam.ui.screens.DiagnosticsScreen
import com.seif.cam.ui.screens.GalleryScreen
import com.seif.cam.ui.screens.SettingsScreen
import com.seif.cam.ui.theme.AmoledBlack
import com.seif.cam.ui.theme.SeifCamTheme
import com.seif.cam.ui.theme.SeifTeal
import com.seif.cam.ui.theme.TextPrimary
import com.seif.cam.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {

    private val volumeShutterTrigger = mutableIntStateOf(0)
    private var currentScreenState = mutableStateOf(AppScreen.CAMERA)
    private lateinit var settings: SeifCamSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, true)

        settings = SeifCamSettings(applicationContext)
        val repo = MediaStoreRepository(applicationContext)

        setContent {
            SeifCamTheme {
                var hasCameraPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                    )
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    hasCameraPermission = results[Manifest.permission.CAMERA] == true
                }

                LaunchedEffect(Unit) {
                    if (!hasCameraPermission) {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.CAMERA,
                                Manifest.permission.RECORD_AUDIO
                            )
                        )
                    }
                }

                val lenses = remember(hasCameraPermission) {
                    if (hasCameraPermission) CameraCapabilitiesProbe.probeAllLenses(applicationContext)
                    else emptyList()
                }

                var screen by currentScreenState

                if (!hasCameraPermission) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(AmoledBlack)
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "SEIF CAM",
                            color = SeifTeal,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 3.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "يحتاج التطبيق إلى صلاحية الكاميرا والميكروفون لتشغيل التصوير الاحترافي والفيديو.",
                            color = TextSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(24.dp))
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.CAMERA,
                                        Manifest.permission.RECORD_AUDIO
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SeifTeal,
                                contentColor = AmoledBlack
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("منح الصلاحيات", fontWeight = FontWeight.Bold, color = AmoledBlack)
                        }
                    }
                } else {
                    BackHandler(enabled = screen != AppScreen.CAMERA) {
                        screen = when (screen) {
                            AppScreen.DIAGNOSTICS -> AppScreen.SETTINGS
                            AppScreen.SETTINGS -> AppScreen.CAMERA
                            AppScreen.GALLERY -> AppScreen.CAMERA
                            AppScreen.CAMERA -> AppScreen.CAMERA
                        }
                    }

                    when (screen) {
                        AppScreen.CAMERA -> CameraScreen(
                            lenses = lenses,
                            settings = settings,
                            repo = repo,
                            volumeShutterTrigger = volumeShutterTrigger.intValue,
                            onOpenGallery = { screen = AppScreen.GALLERY },
                            onOpenSettings = { screen = AppScreen.SETTINGS }
                        )
                        AppScreen.GALLERY -> GalleryScreen(
                            repo = repo,
                            onBack = { screen = AppScreen.CAMERA }
                        )
                        AppScreen.SETTINGS -> SettingsScreen(
                            settings = settings,
                            onOpenDiagnostics = { screen = AppScreen.DIAGNOSTICS },
                            onBack = { screen = AppScreen.CAMERA }
                        )
                        AppScreen.DIAGNOSTICS -> DiagnosticsScreen(
                            lenses = lenses,
                            onBack = { screen = AppScreen.SETTINGS }
                        )
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (currentScreenState.value == AppScreen.CAMERA &&
            settings.volumeKeyShutter &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        ) {
            volumeShutterTrigger.intValue++
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
