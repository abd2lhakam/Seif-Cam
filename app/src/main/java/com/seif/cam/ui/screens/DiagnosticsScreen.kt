package com.seif.cam.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seif.cam.camera.CameraCapabilitiesProbe
import com.seif.cam.model.CameraLensInfo
import com.seif.cam.ui.theme.AmoledBlack
import com.seif.cam.ui.theme.LeicaAmber
import com.seif.cam.ui.theme.SeifTeal
import com.seif.cam.ui.theme.SurfaceDark
import com.seif.cam.ui.theme.TextPrimary
import com.seif.cam.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    lenses: List<CameraLensInfo>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val report = remember(lenses) { CameraCapabilitiesProbe.buildDiagnosticsReport(lenses) }

    Scaffold(
        containerColor = AmoledBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "تشخيص كاميرا Honor",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = TextPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AmoledBlack)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark)
                    .padding(16.dp)
            ) {
                Text(
                    text = "${Build.MANUFACTURER.uppercase()} ${Build.MODEL}",
                    color = SeifTeal,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) • ${lenses.size} عدسات مكتشفة",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            lenses.forEach { lens ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceDark)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "ID ${lens.cameraId} • ${lens.displayName}",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = lens.hardwareLevel,
                            color = if (lens.hardwareLevel == "FULL" || lens.hardwareLevel == "LEVEL_3") SeifTeal else LeicaAmber,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "RAW DNG: ${if (lens.supportsRaw) "مدعوم" else "غير متاح"}  •  Manual: ${if (lens.supportsManualSensor) "كامل" else "محدود"}  •  OIS: ${if (lens.supportsOis) "نعم" else "لا"}  •  EIS: ${if (lens.supportsEis) "نعم" else "لا"}",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "ISO ${lens.isoMin}–${lens.isoMax}  •  ${lens.focalLengthMm.toInt()}mm f/${String.format("%.1f", lens.aperture)}  •  Max ${lens.maxJpegSize.width}×${lens.maxJpegSize.height}${if (lens.highResAvailable) " (HiRes)" else ""}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("SeifCam Report", report))
                    Toast.makeText(context, "تم نسخ تقرير Camera2", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = SeifTeal, contentColor = AmoledBlack),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null)
                Text("  نسخ التقرير التقني", fontWeight = FontWeight.Bold)
            }
        }
    }
}
