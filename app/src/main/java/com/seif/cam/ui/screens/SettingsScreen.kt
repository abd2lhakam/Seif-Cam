package com.seif.cam.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seif.cam.data.SeifCamSettings
import com.seif.cam.model.GridType
import com.seif.cam.model.VideoResolution
import com.seif.cam.ui.theme.AmoledBlack
import com.seif.cam.ui.theme.DividerSubtle
import com.seif.cam.ui.theme.SeifTeal
import com.seif.cam.ui.theme.SurfaceDark
import com.seif.cam.ui.theme.TextPrimary
import com.seif.cam.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: SeifCamSettings,
    onOpenDiagnostics: () -> Unit,
    onBack: () -> Unit
) {
    var showHistogram by remember { mutableStateOf(settings.showHistogram) }
    var showLevel by remember { mutableStateOf(settings.showLevel) }
    var showZebra by remember { mutableStateOf(settings.showZebra) }
    var saveRaw by remember { mutableStateOf(settings.saveRawDng) }
    var watermark by remember { mutableStateOf(settings.watermarkEnabled) }
    var mirrorSelfie by remember { mutableStateOf(settings.mirrorSelfie) }
    var haptics by remember { mutableStateOf(settings.hapticsEnabled) }
    var volumeShutter by remember { mutableStateOf(settings.volumeKeyShutter) }
    var honorCompat by remember { mutableStateOf(settings.honorCompatMode) }
    var jpegQuality by remember { mutableFloatStateOf(settings.jpegQuality.toFloat()) }
    var gridType by remember { mutableStateOf(settings.gridType) }
    var videoRes by remember { mutableStateOf(settings.videoResolution) }
    var videoFps by remember { mutableIntStateOf(settings.videoFps) }

    Scaffold(
        containerColor = AmoledBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "إعدادات Seif Cam",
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Diagnostics CTA Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark)
                    .clickable(onClick = onOpenDiagnostics)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "فحص قدرات كاميرا Honor (Camera2)",
                        color = SeifTeal,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "عرض العدسات، دعم RAW، أقصى ISO، ومواصفات الفيديو",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Icon(Icons.Default.Build, contentDescription = null, tint = SeifTeal)
            }

            SettingsGroup(title = "أدوات التصوير الاحترافي (HUD)") {
                ToggleRow("مخطط الإضاءة الحي (Live Histogram)", showHistogram) {
                    showHistogram = it; settings.showHistogram = it
                }
                HorizontalDivider(color = DividerSubtle)
                ToggleRow("ميزان الأفق الإلكتروني (Horizon Level)", showLevel) {
                    showLevel = it; settings.showLevel = it
                }
                HorizontalDivider(color = DividerSubtle)
                ToggleRow("تنبيه الإضاءة العالية (Highlights Clipping)", showZebra) {
                    showZebra = it; settings.showZebra = it
                }
                HorizontalDivider(color = DividerSubtle)
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("شبكة التكوين", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GridType.entries.forEach { gt ->
                            val selected = gt == gridType
                            val short = when (gt) {
                                GridType.OFF -> "Off"
                                GridType.THIRDS -> "3×3"
                                GridType.GOLDEN -> "φ"
                                GridType.FOUR_BY_FOUR -> "4×4"
                                GridType.CROSSHAIR -> "+"
                            }
                            Text(
                                text = short,
                                color = if (selected) AmoledBlack else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) SeifTeal else AmoledBlack)
                                    .clickable {
                                        gridType = gt
                                        settings.gridType = gt
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            SettingsGroup(title = "جودة الصور والـ RAW") {
                ToggleRow("حفظ RAW (DNG) بجانب JPEG", saveRaw) {
                    saveRaw = it; settings.saveRawDng = it
                }
                HorizontalDivider(color = DividerSubtle)
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("جودة ضغط JPEG", color = TextPrimary, fontSize = 14.sp)
                        Text(
                            "${jpegQuality.toInt()}%",
                            color = SeifTeal,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = jpegQuality,
                        onValueChange = {
                            jpegQuality = it
                            settings.jpegQuality = it.toInt()
                        },
                        valueRange = 80f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = SeifTeal,
                            activeTrackColor = SeifTeal
                        )
                    )
                }
                HorizontalDivider(color = DividerSubtle)
                ToggleRow("إطار توقيع SEIF CAM + بيانات EXIF", watermark) {
                    watermark = it; settings.watermarkEnabled = it
                }
                HorizontalDivider(color = DividerSubtle)
                ToggleRow("عكس صورة السيلفي (Mirror)", mirrorSelfie) {
                    mirrorSelfie = it; settings.mirrorSelfie = it
                }
            }

            SettingsGroup(title = "إعدادات الفيديو السينمائي") {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("دقة الفيديو", color = TextPrimary, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoResolution.entries.forEach { res ->
                            val selected = res == videoRes
                            Text(
                                text = res.label,
                                color = if (selected) AmoledBlack else TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) SeifTeal else AmoledBlack)
                                    .clickable {
                                        videoRes = res
                                        settings.videoResolution = res
                                    }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("معدل الإطارات (FPS)", color = TextPrimary, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(24, 30, 60).forEach { fps ->
                            val selected = fps == videoFps
                            Text(
                                text = "${fps}fps",
                                color = if (selected) AmoledBlack else TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) SeifTeal else AmoledBlack)
                                    .clickable {
                                        videoFps = fps
                                        settings.videoFps = fps
                                    }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            SettingsGroup(title = "التحكم والتوافق") {
                ToggleRow("التقاط بأزرار الصوت (Volume Shutter)", volumeShutter) {
                    volumeShutter = it; settings.volumeKeyShutter = it
                }
                HorizontalDivider(color = DividerSubtle)
                ToggleRow("اهتزاز لمسي خفيف (Haptics)", haptics) {
                    haptics = it; settings.hapticsEnabled = it
                }
                HorizontalDivider(color = DividerSubtle)
                ToggleRow("وضع توافق Honor MagicOS", honorCompat) {
                    honorCompat = it; settings.honorCompatMode = it
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            text = title,
            color = TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceDark)
        ) {
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AmoledBlack,
                checkedTrackColor = SeifTeal
            )
        )
    }
}
