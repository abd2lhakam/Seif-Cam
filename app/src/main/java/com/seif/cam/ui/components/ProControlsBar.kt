package com.seif.cam.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seif.cam.camera.ColorLook
import com.seif.cam.camera.ColorLooks
import com.seif.cam.model.CameraLensInfo
import com.seif.cam.model.ManualSettings
import com.seif.cam.model.ProParameter
import com.seif.cam.model.ShotMetadata
import com.seif.cam.model.WhiteBalancePreset
import com.seif.cam.ui.theme.LeicaAmber
import com.seif.cam.ui.theme.SeifTeal

private val ISO_PRESETS = listOf(null, 50, 100, 200, 400, 800, 1600, 3200, 6400)
private val SHUTTER_PRESETS_NS = listOf(
    null,
    250_000L,       // 1/4000s
    500_000L,       // 1/2000s
    1_000_000L,     // 1/1000s
    2_000_000L,     // 1/500s
    4_000_000L,     // 1/250s
    8_000_000L,     // 1/125s
    16_666_666L,    // 1/60s
    33_333_333L,    // 1/30s
    66_666_666L,    // 1/15s
    125_000_000L,   // 1/8s
    250_000_000L,   // 1/4s
    500_000_000L,   // 1/2s
    1_000_000_000L, // 1s
    2_000_000_000L  // 2s
)

@Composable
fun ProControlsBar(
    lens: CameraLensInfo?,
    manual: ManualSettings,
    selectedParam: ProParameter?,
    onSelectParam: (ProParameter?) -> Unit,
    onManualChange: (ManualSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (selectedParam != null && lens != null) {
            ProParameterRuler(
                param = selectedParam,
                lens = lens,
                manual = manual,
                onManualChange = onManualChange
            )
            Spacer(Modifier.height(6.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProTabChip(
                label = "ISO",
                value = manual.iso?.toString() ?: "A",
                active = selectedParam == ProParameter.ISO,
                isManual = manual.iso != null,
                onClick = { onSelectParam(if (selectedParam == ProParameter.ISO) null else ProParameter.ISO) }
            )
            ProTabChip(
                label = "S",
                value = manual.shutterSpeedNs?.let { ShotMetadata.formatShutter(it) } ?: "A",
                active = selectedParam == ProParameter.SHUTTER,
                isManual = manual.shutterSpeedNs != null,
                onClick = { onSelectParam(if (selectedParam == ProParameter.SHUTTER) null else ProParameter.SHUTTER) }
            )
            ProTabChip(
                label = "EV",
                value = if (manual.exposureCompIndex == 0) "0.0" else String.format(
                    "%+.1f",
                    manual.exposureCompIndex * (lens?.evStep ?: 0.33f)
                ),
                active = selectedParam == ProParameter.EV,
                isManual = manual.exposureCompIndex != 0,
                onClick = { onSelectParam(if (selectedParam == ProParameter.EV) null else ProParameter.EV) }
            )
            ProTabChip(
                label = "WB",
                value = manual.whiteBalancePreset.label.replace("K", ""),
                active = selectedParam == ProParameter.WB,
                isManual = manual.whiteBalancePreset != WhiteBalancePreset.AUTO,
                onClick = { onSelectParam(if (selectedParam == ProParameter.WB) null else ProParameter.WB) }
            )
            ProTabChip(
                label = "MF",
                value = manual.manualFocusDistance?.let { String.format("%.1f", it) } ?: "AF",
                active = selectedParam == ProParameter.FOCUS,
                isManual = manual.manualFocusDistance != null,
                onClick = { onSelectParam(if (selectedParam == ProParameter.FOCUS) null else ProParameter.FOCUS) }
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (manual.aeAfLocked) LeicaAmber.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f))
                    .border(
                        0.8.dp,
                        if (manual.aeAfLocked) LeicaAmber else Color.Transparent,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onManualChange(manual.copy(aeAfLocked = !manual.aeAfLocked)) }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (manual.aeAfLocked) "LOCK" else "AE/AF",
                    color = if (manual.aeAfLocked) LeicaAmber else Color.White.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun ProTabChip(
    label: String,
    value: String,
    active: Boolean,
    isManual: Boolean,
    onClick: () -> Unit
) {
    val accent = when {
        active -> SeifTeal
        isManual -> LeicaAmber
        else -> Color.White.copy(alpha = 0.85f)
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) SeifTeal.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = accent.copy(alpha = 0.72f),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = value,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun ProParameterRuler(
    param: ProParameter,
    lens: CameraLensInfo,
    manual: ManualSettings,
    onManualChange: (ManualSettings) -> Unit
) {
    val scrollState = rememberScrollState()
    when (param) {
        ProParameter.ISO -> {
            val valid = ISO_PRESETS.filter { it == null || it in lens.isoMin..lens.isoMax }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                valid.forEach { isoVal ->
                    val selected = manual.iso == isoVal
                    RulerPill(
                        text = isoVal?.toString() ?: "AUTO",
                        selected = selected,
                        onClick = { onManualChange(manual.copy(iso = isoVal)) }
                    )
                }
            }
        }
        ProParameter.SHUTTER -> {
            val valid = SHUTTER_PRESETS_NS.filter { it == null || it in lens.exposureMinNs..lens.exposureMaxNs }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                valid.forEach { ns ->
                    val selected = manual.shutterSpeedNs == ns
                    RulerPill(
                        text = ns?.let { ShotMetadata.formatShutter(it) } ?: "AUTO",
                        selected = selected,
                        onClick = { onManualChange(manual.copy(shutterSpeedNs = ns)) }
                    )
                }
            }
        }
        ProParameter.EV -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = String.format("%+.1f EV", manual.exposureCompIndex * lens.evStep),
                    color = LeicaAmber,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = manual.exposureCompIndex.toFloat(),
                    onValueChange = { onManualChange(manual.copy(exposureCompIndex = it.toInt())) },
                    valueRange = lens.evMin.toFloat()..lens.evMax.toFloat(),
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = LeicaAmber,
                        activeTrackColor = LeicaAmber,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    )
                )
                RulerPill(
                    text = "0",
                    selected = manual.exposureCompIndex == 0,
                    onClick = { onManualChange(manual.copy(exposureCompIndex = 0)) }
                )
            }
        }
        ProParameter.WB -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WhiteBalancePreset.entries.forEach { preset ->
                    RulerPill(
                        text = preset.label,
                        selected = manual.whiteBalancePreset == preset,
                        onClick = { onManualChange(manual.copy(whiteBalancePreset = preset)) }
                    )
                }
            }
        }
        ProParameter.FOCUS -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RulerPill(
                    text = "AF",
                    selected = manual.manualFocusDistance == null,
                    onClick = { onManualChange(manual.copy(manualFocusDistance = null)) }
                )
                val maxDist = lens.minFocusDistance.coerceAtLeast(1f)
                Slider(
                    value = manual.manualFocusDistance ?: 0f,
                    onValueChange = { onManualChange(manual.copy(manualFocusDistance = it)) },
                    valueRange = 0f..maxDist,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = SeifTeal,
                        activeTrackColor = SeifTeal,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    )
                )
                Text(
                    text = manual.manualFocusDistance?.let {
                        if (it < 0.2f) "∞" else String.format("%.1fD", it)
                    } ?: "AUTO",
                    color = SeifTeal,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun RulerPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) SeifTeal else Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            color = if (selected) Color.Black else Color.White,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun LookSelectorStrip(
    selectedLook: ColorLook,
    intensity: Float,
    onLookSelected: (ColorLook) -> Unit,
    onIntensityChanged: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.78f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ColorLooks.all.forEach { look ->
                val active = look.id == selectedLook.id
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onLookSelected(look) }
                        .padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(look.swatchHex))
                            .border(
                                width = if (active) 2.dp else 0.5.dp,
                                color = if (active) SeifTeal else Color.White.copy(alpha = 0.35f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = look.shortLabel,
                            color = Color.Black.copy(alpha = 0.85f),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = look.name,
                        color = if (active) SeifTeal else Color.White.copy(alpha = 0.72f),
                        fontSize = 9.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
        if (selectedLook.id != "natural") {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "INTENSITY",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
                Slider(
                    value = intensity,
                    onValueChange = onIntensityChanged,
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = SeifTeal,
                        activeTrackColor = SeifTeal,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    )
                )
                Text(
                    text = "${(intensity * 100).toInt()}%",
                    color = SeifTeal,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
