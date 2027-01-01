package com.example.ui.components

import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.LocalAppStrings
import com.example.data.media.MediaHelper
import com.example.data.media.MediaValidation
import com.example.data.media.PickedFileInfo
import com.example.data.media.PreparedImage
import com.example.data.media.VideoMetadata
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.LocalRysalColors
import kotlinx.coroutines.delay

/**
 * Full-screen image viewer supporting pinch-zoom, pan, double-tap reset, and corrupt-data fallback.
 */
@Composable
fun ZoomableImageViewerDialog(
    base64: String,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val bmp = remember(base64) { MediaHelper.decodeBase64Bitmap(base64) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        offset = if (nextScale > 1f) {
                            Offset(
                                x = (offset.x + pan.x).coerceIn(-600f, 600f),
                                y = (offset.y + pan.y).coerceIn(-800f, 800f)
                            )
                        } else Offset.Zero
                    }
                }
        ) {
            if (bmp != null) {
                AsyncImage(
                    model = bmp,
                    contentDescription = if (strings.isArabic) "عرض الصورة" else "Photo preview",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                    contentScale = ContentScale.Fit
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.BrokenImage,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = if (strings.isArabic) "تعذّر فك تشفير الصورة أو البيانات تالفة." else "Unable to decode image data.",
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .testTag("image_viewer_close_button")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White)
            }
        }
    }
}

/**
 * Pre-send preview dialog for gallery & camera photos with optional caption and size info.
 */
@Composable
fun ImagePreviewSendDialog(
    prepared: PreparedImage,
    onConfirmSend: (caption: String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    var caption by remember { mutableStateOf("") }
    val bmp = remember(prepared.base64) { MediaHelper.decodeBase64Bitmap(prepared.base64) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (strings.isArabic) "معاينة الصورة قبل الإرسال" else "Preview photo",
                color = rysal.accentStrong,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 240.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (bmp != null) {
                        AsyncImage(
                            model = bmp,
                            contentDescription = if (strings.isArabic) "صورة مختارة" else "Selected photo",
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Icon(Icons.Rounded.BrokenImage, null, tint = rysal.bubbleMeta, modifier = Modifier.size(40.dp))
                    }
                }
                Text(
                    text = "${prepared.width}×${prepared.height} • ${MediaHelper.formatFileSize(prepared.compressedBytes.toLong())}" +
                        if (strings.isArabic) " (مضغوطة للإرسال المباشر)" else " (compressed inline)",
                    style = MaterialTheme.typography.labelSmall,
                    color = rysal.bubbleMeta
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(400) },
                    label = { Text(if (strings.isArabic) "تعليق (اختياري)" else "Caption (optional)") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("image_preview_caption_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmSend(caption.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = rysal.accent, contentColor = Color.White),
                modifier = Modifier.testTag("image_preview_send_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.send)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

/**
 * Pre-send preview dialog for picked videos with real thumbnail, duration, and honest Spark-plan notice.
 */
@Composable
fun VideoPreviewSendDialog(
    fileInfo: PickedFileInfo,
    metadata: VideoMetadata,
    onConfirmSend: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (strings.isArabic) "معاينة الفيديو" else "Video preview",
                color = rysal.accentStrong,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0B141A)),
                    contentAlignment = Alignment.Center
                ) {
                    if (metadata.thumbnail != null) {
                        AsyncImage(
                            model = metadata.thumbnail,
                            contentDescription = if (strings.isArabic) "مصغّرة الفيديو" else "Video thumbnail",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(Icons.Rounded.Videocam, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(48.dp))
                    }
                    Surface(
                        color = Color(0xAA000000),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                    ) {
                        Text(
                            text = MediaValidation.formatDurationMs(metadata.durationMs),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = fileInfo.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(MediaHelper.formatFileSize(fileInfo.sizeBytes))
                        if (metadata.width > 0 && metadata.height > 0) append(" • ${metadata.width}×${metadata.height}")
                        if (metadata.durationMs > 0L) append(" • ${MediaValidation.formatDurationMs(metadata.durationMs)}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = rysal.bubbleMeta
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = rysal.accentSoftBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = rysal.accentStrong, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (strings.isArabic)
                                "ملاحظة: خدمة Firebase Storage غير مفعّلة في هذا المشروع بعد. سيتم حفظ نسخة محلية للتشغيل على جهازك وإرسال بطاقة بيانات الفيديو فقط (دون رفع سحابي كامل)."
                            else
                                "Note: Firebase Storage is not enabled on this project yet. A local copy will play on this device, while only video metadata is shared remotely.",
                            style = MaterialTheme.typography.labelSmall,
                            color = rysal.accentStrong
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmSend,
                colors = ButtonDefaults.buttonColors(containerColor = rysal.accent, contentColor = Color.White),
                modifier = Modifier.testTag("video_preview_send_button")
            ) {
                Text(if (strings.isArabic) "إرسال البيانات" else "Send metadata")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

/**
 * Pre-send preview dialog for documents and generic safe files.
 */
@Composable
fun FilePreviewSendDialog(
    fileInfo: PickedFileInfo,
    onConfirmSend: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    val ext = MediaValidation.extractExtension(fileInfo.name).uppercase().ifBlank { "FILE" }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (strings.isArabic) "تأكيد إرسال الملف" else "Send file",
                color = rysal.accentStrong,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = rysal.accentSoftBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(rysal.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.Description, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Text(ext.take(4), color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fileInfo.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${MediaHelper.formatFileSize(fileInfo.sizeBytes)} • ${fileInfo.mimeType}",
                                style = MaterialTheme.typography.labelSmall,
                                color = rysal.bubbleMeta,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Text(
                    text = if (strings.isArabic)
                        "ملاحظة صادقة: نقل الملفات السحابي بين جهازين يتطلب تفعيل Firebase Storage. حاليًا تُحفظ نسخة محلية على جهازك لفتحها فورًا وتُشارك بيانات الملف في المحادثة."
                    else
                        "Honest note: Cross-device binary file transfer requires Firebase Storage. Right now a local copy is cached for instant open on this device and metadata is shared in chat.",
                    style = MaterialTheme.typography.labelSmall,
                    color = rysal.bubbleMeta
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmSend,
                colors = ButtonDefaults.buttonColors(containerColor = rysal.accent, contentColor = Color.White),
                modifier = Modifier.testTag("file_preview_send_button")
            ) {
                Text(strings.send)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

/**
 * In-app VideoView player with play/pause, seek slider, mute toggle, error handling,
 * and strict resource cleanup on dismissal.
 */
@Composable
fun VideoPlayerDialog(
    videoUri: Uri,
    title: String,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var durationMs by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableIntStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isPlaying, videoViewRef) {
        while (isPlaying) {
            val vv = videoViewRef
            if (vv != null) {
                runCatching {
                    positionMs = vv.currentPosition.coerceAtLeast(0)
                    durationMs = vv.duration.coerceAtLeast(durationMs)
                }
            }
            delay(250L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                videoViewRef?.stopPlayback()
            }
            mediaPlayerRef = null
            videoViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (errorMsg == null) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(videoUri)
                            setOnPreparedListener { mp ->
                                mediaPlayerRef = mp
                                durationMs = mp.duration.coerceAtLeast(0)
                                mp.setVolume(if (isMuted) 0f else 1f, if (isMuted) 0f else 1f)
                                start()
                                isPlaying = true
                            }
                            setOnCompletionListener {
                                isPlaying = false
                                positionMs = durationMs
                            }
                            setOnErrorListener { _, _, _ ->
                                isPlaying = false
                                errorMsg = if (strings.isArabic) "تعذّر تشغيل الفيديو." else "Failed to play video."
                                true
                            }
                            videoViewRef = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.Videocam, null, tint = CrimsonDanger, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(errorMsg.orEmpty(), color = Color.White, textAlign = TextAlign.Center)
                }
            }

            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .background(Color(0x88000000))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("video_player_close_button")) {
                    Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White)
                }
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    isMuted = !isMuted
                    runCatching {
                        val vol = if (isMuted) 0f else 1f
                        mediaPlayerRef?.setVolume(vol, vol)
                    }
                }) {
                    Icon(
                        if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        contentDescription = if (isMuted) "Unmute" else "Mute",
                        tint = Color.White
                    )
                }
            }

            // Bottom playback controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color(0x99000000))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                if (durationMs > 0) {
                    Slider(
                        value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                        onValueChange = { v ->
                            positionMs = v.toInt()
                            runCatching { videoViewRef?.seekTo(positionMs) }
                        },
                        valueRange = 0f..durationMs.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(0xFF25D366),
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                        )
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = MediaValidation.formatDurationMs(positionMs.toLong()),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                    IconButton(
                        onClick = {
                            val vv = videoViewRef ?: return@IconButton
                            if (isPlaying) {
                                runCatching { vv.pause() }
                                isPlaying = false
                            } else {
                                runCatching {
                                    if (positionMs >= durationMs && durationMs > 0) vv.seekTo(0)
                                    vv.start()
                                }
                                isPlaying = true
                            }
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF00A884))
                            .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                            .testTag("video_player_play_pause")
                    ) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White
                        )
                    }
                    Text(
                        text = MediaValidation.formatDurationMs(durationMs.toLong()),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}
