package com.seif.cam.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import com.seif.cam.data.MediaStoreRepository
import com.seif.cam.model.MediaItem
import com.seif.cam.ui.theme.AmoledBlack
import com.seif.cam.ui.theme.LeicaAmber
import com.seif.cam.ui.theme.RecordRed
import com.seif.cam.ui.theme.SeifTeal
import com.seif.cam.ui.theme.SurfaceDark
import com.seif.cam.ui.theme.TextPrimary
import com.seif.cam.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    repo: MediaStoreRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var selected by remember { mutableStateOf<MediaItem?>(null) }
    var confirmDelete by remember { mutableStateOf<MediaItem?>(null) }

    LaunchedEffect(Unit) {
        items = repo.loadRecentMedia(80)
    }

    Scaffold(
        containerColor = AmoledBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (selected == null) "معرض Seif Cam (${items.size})" else selected!!.displayName,
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selected != null) selected = null else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = TextPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AmoledBlack)
            )
        }
    ) { padding ->
        if (selected != null) {
            val item = selected!!
            MediaDetailView(
                item = item,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                onShare = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = if (item.isVideo) "video/*" else "image/*"
                        putExtra(Intent.EXTRA_STREAM, item.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "مشاركة"))
                },
                onOpenExternal = {
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(item.uri, if (item.isVideo) "video/*" else "image/*")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(viewIntent) }
                },
                onDelete = { confirmDelete = item }
            )
        } else if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "لا توجد صور أو فيديوهات بعد — ابدأ التصوير من Seif Cam",
                    color = TextSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(items, key = { it.uri.toString() }) { item ->
                    MediaGridTile(item = item, onClick = { selected = item })
                }
            }
        }
    }

    if (confirmDelete != null) {
        val target = confirmDelete!!
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = SurfaceDark,
            title = { Text("حذف الملف؟", color = TextPrimary) },
            text = { Text("سيتم حذف ${target.displayName} نهائياً من الجهاز.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val ok = repo.deleteMedia(target.uri)
                        if (ok) {
                            items = items.filterNot { it.uri == target.uri }
                            selected = null
                            Toast.makeText(context, "تم الحذف", Toast.LENGTH_SHORT).show()
                        }
                        confirmDelete = null
                    }
                }) { Text("حذف", color = RecordRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("إلغاء", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun MediaGridTile(item: MediaItem, onClick: () -> Unit) {
    val context = LocalContext.current
    var thumb by remember(item.uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.uri) {
        thumb = withContext(Dispatchers.IO) {
            loadThumbnail(context, item.uri, item.isVideo, 360)
        }
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .background(SurfaceDark)
            .clickable(onClick = onClick)
    ) {
        thumb?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (item.isRaw) {
            Text(
                text = "DNG",
                color = AmoledBlack,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .background(SeifTeal, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
        if (item.isVideo) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Video",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(30.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                    .padding(4.dp)
            )
        }
    }
}

@Composable
private fun MediaDetailView(
    item: MediaItem,
    modifier: Modifier = Modifier,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var preview by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    var exifSummary by remember(item.uri) { mutableStateOf("") }

    LaunchedEffect(item.uri) {
        withContext(Dispatchers.IO) {
            preview = loadThumbnail(context, item.uri, item.isVideo, 1440)
            if (!item.isVideo) {
                exifSummary = readExifSummary(context, item.uri)
            }
        }
    }

    val dateStr = remember(item.dateAddedSec) {
        SimpleDateFormat("yyyy-MM-dd  HH:mm", Locale.US).format(Date(item.dateAddedSec * 1000L))
    }
    val sizeMb = String.format(Locale.US, "%.2f MB", item.sizeBytes / (1024f * 1024f))

    Column(modifier = modifier.background(AmoledBlack)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable(onClick = onOpenExternal),
            contentAlignment = Alignment.Center
        ) {
            preview?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (item.isVideo) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "تشغيل",
                    tint = Color.White,
                    modifier = Modifier
                        .size(64.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                        .padding(10.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .border(0.5.dp, Color.White.copy(alpha = 0.08f))
                .padding(16.dp)
        ) {
            Text(
                text = "$dateStr   •   $sizeMb   •   ${item.width}×${item.height}",
                color = TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            if (exifSummary.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = exifSummary,
                    color = LeicaAmber,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = SeifTeal)
                    Spacer(Modifier.size(6.dp))
                    Text("مشاركة", color = SeifTeal)
                }
                TextButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = RecordRed)
                    Spacer(Modifier.size(6.dp))
                    Text("حذف", color = RecordRed)
                }
            }
        }
    }
}

private fun loadThumbnail(context: android.content.Context, uri: Uri, isVideo: Boolean, maxDim: Int): Bitmap? {
    return runCatching {
        if (isVideo) {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(0)
            retriever.release()
            frame
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }
    }.getOrNull()
}

private fun readExifSummary(context: android.content.Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            val parts = mutableListOf<String>()
            exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { parts += "f/$it" }
            exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.toDoubleOrNull()?.let { sec ->
                parts += if (sec >= 0.5) String.format("%.1fs", sec) else "1/${(1.0 / sec).toInt()}s"
            }
            exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { parts += "ISO $it" }
            exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.let { parts += "${it}mm" }
            parts.joinToString("  •  ")
        } ?: ""
    }.getOrDefault("")
}
