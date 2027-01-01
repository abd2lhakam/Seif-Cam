package com.seif.cam.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seif.cam.model.GridType
import com.seif.cam.ui.theme.LeicaAmber
import com.seif.cam.ui.theme.RecordRed
import com.seif.cam.ui.theme.SeifTeal
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CompositionGridOverlay(
    gridType: GridType,
    modifier: Modifier = Modifier
) {
    if (gridType == GridType.OFF) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val lineColor = Color.White.copy(alpha = 0.28f)
        val stroke = 1.dp.toPx()
        val w = size.width
        val h = size.height

        when (gridType) {
            GridType.THIRDS -> {
                for (i in 1..2) {
                    val x = w * i / 3f
                    val y = h * i / 3f
                    drawLine(lineColor, Offset(x, 0f), Offset(x, h), stroke)
                    drawLine(lineColor, Offset(0f, y), Offset(w, y), stroke)
                }
            }
            GridType.GOLDEN -> {
                val g1 = 0.382f
                val g2 = 0.618f
                drawLine(lineColor, Offset(w * g1, 0f), Offset(w * g1, h), stroke)
                drawLine(lineColor, Offset(w * g2, 0f), Offset(w * g2, h), stroke)
                drawLine(lineColor, Offset(0f, h * g1), Offset(w, h * g1), stroke)
                drawLine(lineColor, Offset(0f, h * g2), Offset(w, h * g2), stroke)
            }
            GridType.FOUR_BY_FOUR -> {
                for (i in 1..3) {
                    val x = w * i / 4f
                    val y = h * i / 4f
                    drawLine(lineColor, Offset(x, 0f), Offset(x, h), stroke)
                    drawLine(lineColor, Offset(0f, y), Offset(w, y), stroke)
                }
            }
            GridType.CROSSHAIR -> {
                val cx = w / 2f
                val cy = h / 2f
                val arm = 18.dp.toPx()
                drawLine(SeifTeal.copy(alpha = 0.7f), Offset(cx - arm, cy), Offset(cx + arm, cy), 1.5.dp.toPx())
                drawLine(SeifTeal.copy(alpha = 0.7f), Offset(cx, cy - arm), Offset(cx, cy + arm), 1.5.dp.toPx())
            }
            GridType.OFF -> Unit
        }
    }
}

@Composable
fun HorizonLevelOverlay(
    rollDegrees: Float,
    isLevel: Boolean,
    modifier: Modifier = Modifier
) {
    val activeColor = if (isLevel) SeifTeal else Color.White.copy(alpha = 0.55f)
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(160.dp)) {
            val cy = size.height / 2f
            val cx = size.width / 2f
            // Fixed reference ticks
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(10.dp.toPx(), cy),
                end = Offset(28.dp.toPx(), cy),
                strokeWidth = 1.5.dp.toPx()
            )
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(size.width - 28.dp.toPx(), cy),
                end = Offset(size.width - 10.dp.toPx(), cy),
                strokeWidth = 1.5.dp.toPx()
            )
            // Rotating level bar
            rotate(degrees = rollDegrees.coerceIn(-45f, 45f), pivot = Offset(cx, cy)) {
                drawLine(
                    color = activeColor,
                    start = Offset(34.dp.toPx(), cy),
                    end = Offset(size.width - 34.dp.toPx(), cy),
                    strokeWidth = if (isLevel) 2.5.dp.toPx() else 1.5.dp.toPx()
                )
            }
        }
        if (abs(rollDegrees) > 1.2f && abs(rollDegrees) < 35f) {
            Text(
                text = "${String.format("%.1f", abs(rollDegrees))}°",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.offset(y = 18.dp)
            )
        }
    }
}

@Composable
fun LiveHistogramWidget(
    bins: FloatArray,
    overexposedPercent: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.48f))
            .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.width(86.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LUMA",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            if (overexposedPercent > 0.03f) {
                Text(
                    text = "CLIP ${(overexposedPercent * 100).toInt()}%",
                    color = RecordRed,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Canvas(
            modifier = Modifier
                .width(86.dp)
                .height(30.dp)
        ) {
            if (bins.isEmpty()) return@Canvas
            val path = Path().apply {
                moveTo(0f, size.height)
                val step = size.width / (bins.size - 1).coerceAtLeast(1)
                bins.forEachIndexed { idx, value ->
                    val x = idx * step
                    val y = size.height - (value.coerceIn(0f, 1f) * size.height)
                    lineTo(x, y)
                }
                lineTo(size.width, size.height)
                close()
            }
            drawPath(path = path, color = Color.White.copy(alpha = 0.35f))
            drawPath(path = path, color = SeifTeal.copy(alpha = 0.85f), style = Stroke(width = 1.dp.toPx()))
        }
    }
}

@Composable
fun ZebraWarningPill(
    overexposedPercent: Float,
    modifier: Modifier = Modifier
) {
    if (overexposedPercent < 0.04f) return
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(RecordRed.copy(alpha = 0.85f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = "HIGHLIGHTS ${(overexposedPercent * 100).toInt()}%",
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun FocusReticleOverlay(
    tapPoint: Offset?,
    isLocked: Boolean,
    modifier: Modifier = Modifier
) {
    if (tapPoint == null) return
    val scale by animateFloatAsState(targetValue = 1f, label = "focusScale")
    val color = if (isLocked) LeicaAmber else SeifTeal
    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    x = (tapPoint.x - 32.dp.toPx()).roundToInt(),
                    y = (tapPoint.y - 32.dp.toPx()).roundToInt()
                )
            }
            .size((64 * scale).dp)
            .border(1.5.dp, color, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.BottomCenter
    ) {
        if (isLocked) {
            Text(
                text = "AE/AF",
                color = LeicaAmber,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .offset(y = 14.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
fun LiveExposureBadge(
    iso: Int?,
    shutterNs: Long?,
    lookName: String,
    isRaw: Boolean,
    modifier: Modifier = Modifier
) {
    val shutterStr = shutterNs?.let {
        val sec = it / 1_000_000_000.0
        if (sec >= 0.5) String.format("%.1fs", sec)
        else "1/${(1.0 / sec).toInt().coerceAtLeast(1)}s"
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iso != null) {
            Text("ISO $iso", color = Color.White, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        if (shutterStr != null) {
            Text(shutterStr, color = Color.White, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        if (lookName != "Natural") {
            Text(lookName.uppercase(), color = LeicaAmber, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        if (isRaw) {
            Text("DNG", color = SeifTeal, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun CountdownOverlay(secondsLeft: Int) {
    if (secondsLeft <= 0) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.25f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$secondsLeft",
            color = Color.White,
            fontSize = 84.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.alpha(0.92f)
        )
    }
}

@Composable
fun RecordingIndicator(durationSec: Long, resolutionLabel: String, fps: Int) {
    val mm = durationSec / 60
    val ss = durationSec % 60
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(RecordRed)
        )
        Text(
            text = String.format("%02d:%02d", mm, ss),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = "$resolutionLabel • ${fps}fps",
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
