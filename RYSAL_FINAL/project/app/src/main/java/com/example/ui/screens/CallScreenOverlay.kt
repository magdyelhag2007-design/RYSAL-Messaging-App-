package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.LocalAppStrings
import com.example.data.calls.ActiveCallUiState
import com.example.data.calls.CallPhase
import com.example.data.model.CallType
import com.example.data.model.CallVideoQuality
import com.example.data.model.VirtualBackdrop
import com.example.ui.components.LuxuryAvatar
import com.example.ui.components.formatVoiceDuration
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.WaGreenAction
import com.example.ui.theme.WaGreenBright
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@Composable
fun CallScreenOverlay(
    state: ActiveCallUiState,
    hasRemoteVideo: Boolean,
    eglBaseContextProvider: () -> EglBase.Context,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onHangUp: () -> Unit,
    onRetry: (() -> Unit)? = null,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onAttachLocalRenderer: (SurfaceViewRenderer?) -> Unit,
    onAttachRemoteRenderer: (SurfaceViewRenderer?) -> Unit,
    peerAvatarBase64: String? = null,
    peerIsOwner: Boolean = false,
    onSelectVideoQuality: ((CallVideoQuality) -> Unit)? = null,
    onSelectVirtualBackdrop: ((VirtualBackdrop) -> Unit)? = null,
    onToggleNoiseSuppression: (() -> Unit)? = null,
    selectedTranslateLang: String = "ar",
    onSelectTranslateLang: ((String) -> Unit)? = null
) {
    val visible = state.phase != CallPhase.IDLE
    val strings = LocalAppStrings.current
    var activeToolPanel by remember(state.callId) { mutableStateOf<String?>(null) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(200))
    ) {
        BackHandler(enabled = visible) {
            // Require explicit Hang Up / Reject / Close button during a call
            if (state.phase == CallPhase.FAILED || state.phase == CallPhase.ENDED) {
                onHangUp()
            }
        }

        val isVideo = state.callType == CallType.VIDEO
        val showLiveVideo = isVideo && (
            state.phase == CallPhase.CONNECTED ||
                state.phase == CallPhase.CONNECTING ||
                state.phase == CallPhase.OUTGOING_RINGING
            )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0B141A), Color(0xFF0E2921), Color(0xFF0B141A))
                    )
                )
        ) {
            // Full-screen Remote Video Renderer (real WebRTC track)
            if (showLiveVideo) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).apply {
                            init(eglBaseContextProvider(), null)
                            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                            setEnableHardwareScaler(true)
                            onAttachRemoteRenderer(this)
                        }
                    },
                    onRelease = { view ->
                        onAttachRemoteRenderer(null)
                        try {
                            view.release()
                        } catch (_: Exception) {
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xB8000000),
                                    Color(0x14000000),
                                    Color(0x14000000),
                                    Color(0xD4000000)
                                )
                            )
                        )
                )
            }

            // Center Avatar + Pulsing WhatsApp Emerald Rings
            if (!showLiveVideo || !hasRemoteVideo) {
                val pulse = rememberInfiniteTransition(label = "callPulse")
                val ringScale by pulse.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.5f,
                    animationSpec = infiniteRepeatable(tween(1450), RepeatMode.Restart),
                    label = "ringScale"
                )
                val ringAlpha by pulse.animateFloat(
                    initialValue = 0.52f,
                    targetValue = 0f,
                    animationSpec = infiniteRepeatable(tween(1450), RepeatMode.Restart),
                    label = "ringAlpha"
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state.phase == CallPhase.OUTGOING_RINGING ||
                            state.phase == CallPhase.INCOMING_RINGING ||
                            state.phase == CallPhase.CONNECTING ||
                            state.isReconnecting
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(138.dp)
                                    .scale(ringScale)
                                    .alpha(ringAlpha)
                                    .clip(CircleShape)
                                    .border(2.dp, WaGreenBright, CircleShape)
                            )
                            Box(
                                modifier = Modifier
                                    .size(124.dp)
                                    .scale((ringScale + 0.14f).coerceAtMost(1.62f))
                                    .alpha(ringAlpha * 0.65f)
                                    .clip(CircleShape)
                                    .background(WaGreenAction.copy(alpha = 0.22f))
                            )
                        }
                        LuxuryAvatar(
                            name = state.peerName.ifBlank { "RYSAL" },
                            size = 124.dp,
                            isOwnerBadge = peerIsOwner,
                            avatarBase64 = peerAvatarBase64
                        )
                    }
                    Spacer(Modifier.height(26.dp))
                    Text(
                        text = state.peerName.ifBlank { "RYSAL" },
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFE9EDEF),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = when {
                            state.isReconnecting -> state.statusText
                            state.phase == CallPhase.CONNECTED -> formatVoiceDuration(state.durationSec)
                            else -> state.statusText
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = when {
                            state.phase == CallPhase.FAILED -> CrimsonDanger
                            state.isReconnecting -> Color(0xFFFFB74D)
                            else -> WaGreenBright
                        },
                        textAlign = TextAlign.Center
                    )
                    if (!state.errorDetail.isNullOrBlank() && state.phase == CallPhase.FAILED) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = CrimsonDanger.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.border(0.8.dp, CrimsonDanger.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        ) {
                            Text(
                                text = state.errorDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFFE5E2),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Top Call Header
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0x880B141A),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.border(
                            0.8.dp,
                            (if (state.hasTurnRelay) EmeraldOnline else Color(0xFF9FB2B9)).copy(alpha = 0.45f),
                            RoundedCornerShape(20.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isReconnecting) Icons.Rounded.WifiOff else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (state.isReconnecting) Color(0xFFFFB74D) else WaGreenBright,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isVideo) "RYSAL Video • ${state.iceModeLabel}" else "RYSAL Voice • ${state.iceModeLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (state.isReconnecting) Color(0xFFFFB74D) else Color(0xFFD9FDD3)
                            )
                        }
                    }

                    // Real getStats() Network Quality Pill
                    if (state.phase == CallPhase.CONNECTED) {
                        val ns = state.networkStats
                        val qColor = when (ns.qualityLabel) {
                            "EXCELLENT" -> EmeraldOnline
                            "GOOD" -> WaGreenBright
                            "FAIR" -> Color(0xFFFFC107)
                            "POOR" -> CrimsonDanger
                            else -> Color(0xFFB0BEC5)
                        }
                        val qText = when (ns.qualityLabel) {
                            "EXCELLENT" -> if (strings.isArabic) "ممتاز" else "Excellent"
                            "GOOD" -> if (strings.isArabic) "جيد" else "Good"
                            "FAIR" -> if (strings.isArabic) "متوسط" else "Fair"
                            "POOR" -> if (strings.isArabic) "ضعيف" else "Poor"
                            else -> if (strings.isArabic) "قياس..." else "Measuring"
                        }
                        val rttSuffix = if (ns.rttMs >= 0) " • ${ns.rttMs}ms" else ""
                        Surface(
                            color = Color(0x880B141A),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .border(0.8.dp, qColor.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                                .testTag("call_network_stats_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SignalCellularAlt,
                                    contentDescription = "Network quality",
                                    tint = qColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "$qText$rttSuffix",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = qColor
                                )
                            }
                        }
                    }
                }

                if (showLiveVideo && hasRemoteVideo) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = state.peerName,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = if (state.isReconnecting) state.statusText
                        else if (state.phase == CallPhase.CONNECTED) formatVoiceDuration(state.durationSec)
                        else state.statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.isReconnecting) Color(0xFFFFB74D) else WaGreenBright
                    )
                }
            }

            // PiP Local Camera Mirror (+ Virtual Privacy Backdrop Tint/Frame)
            if (showLiveVideo && state.isCameraEnabled) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 86.dp, end = 16.dp)
                        .size(width = 110.dp, height = 156.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            1.5.dp,
                            when (state.virtualBackdrop) {
                                VirtualBackdrop.EMERALD -> EmeraldOnline
                                VirtualBackdrop.DARK -> Color(0xFF455A64)
                                VirtualBackdrop.BLUR -> Color(0xFFB2DFDB)
                                VirtualBackdrop.NONE -> WaGreenAction.copy(alpha = 0.85f)
                            },
                            RoundedCornerShape(18.dp)
                        )
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                init(eglBaseContextProvider(), null)
                                setZOrderMediaOverlay(true)
                                setMirror(true)
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                onAttachLocalRenderer(this)
                            }
                        },
                        onRelease = { view ->
                            onAttachLocalRenderer(null)
                            try {
                                view.release()
                            } catch (_: Exception) {
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (state.virtualBackdrop != VirtualBackdrop.NONE) {
                        val backdropTint = when (state.virtualBackdrop) {
                            VirtualBackdrop.BLUR -> Color(0x55DCE7EA)
                            VirtualBackdrop.DARK -> Color(0x780B141A)
                            VirtualBackdrop.EMERALD -> Color(0x66005C4B)
                            VirtualBackdrop.NONE -> Color.Transparent
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(backdropTint)
                        )
                        Text(
                            text = when (state.virtualBackdrop) {
                                VirtualBackdrop.BLUR -> if (strings.isArabic) "تمويه" else "Blur"
                                VirtualBackdrop.DARK -> if (strings.isArabic) "داكن" else "Dark"
                                VirtualBackdrop.EMERALD -> "RYSAL"
                                VirtualBackdrop.NONE -> ""
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 6.dp)
                                .background(Color(0x88000000), RoundedCornerShape(8.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Bottom Action Dock
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Expandable Phase 2 Tool Panel (Video Quality / Virtual Backdrop / Live Translator Disclosure)
                AnimatedVisibility(visible = activeToolPanel != null && state.phase != CallPhase.ENDED && state.phase != CallPhase.FAILED) {
                    Surface(
                        color = Color(0xE6142026),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .border(0.8.dp, Color(0x38FFFFFF), RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (activeToolPanel) {
                                "quality" -> {
                                    Text(
                                        text = if (strings.isArabic) "جودة الفيديو (تُطبَّق على مرسل WebRTC)" else "Video Quality (WebRTC Sender)",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(CallVideoQuality.entries) { q ->
                                            val label = when (q) {
                                                CallVideoQuality.AUTO -> if (strings.isArabic) "تلقائي" else "Auto"
                                                CallVideoQuality.LOW_240P -> "240p"
                                                CallVideoQuality.MEDIUM_480P -> "480p"
                                                CallVideoQuality.HD_720P -> "720p HD"
                                            }
                                            FilterChip(
                                                selected = state.videoQuality == q,
                                                onClick = { onSelectVideoQuality?.invoke(q) },
                                                label = { Text(label) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = WaGreenAction,
                                                    selectedLabelColor = Color.White,
                                                    labelColor = Color(0xFFE0F2EE)
                                                )
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (strings.isArabic) "الشبكة الحالية: ${state.networkStats.candidateType.uppercase()} • ${if (state.networkStats.rttMs >= 0) "${state.networkStats.rttMs}ms" else "—"}"
                                        else "Route: ${state.networkStats.candidateType.uppercase()} • ${if (state.networkStats.rttMs >= 0) "${state.networkStats.rttMs}ms" else "—"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFB2DFDB)
                                    )
                                }

                                "backdrop" -> {
                                    Text(
                                        text = if (strings.isArabic) "خلفية الخصوصية المرئية" else "Privacy Backdrop Overlay",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(VirtualBackdrop.entries) { bd ->
                                            val label = when (bd) {
                                                VirtualBackdrop.NONE -> if (strings.isArabic) "طبيعي" else "None"
                                                VirtualBackdrop.BLUR -> if (strings.isArabic) "تمويه" else "Blur"
                                                VirtualBackdrop.DARK -> if (strings.isArabic) "داكن" else "Dark"
                                                VirtualBackdrop.EMERALD -> if (strings.isArabic) "زمردي" else "Emerald"
                                            }
                                            FilterChip(
                                                selected = state.virtualBackdrop == bd,
                                                onClick = { onSelectVirtualBackdrop?.invoke(bd) },
                                                label = { Text(label) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = WaGreenAction,
                                                    selectedLabelColor = Color.White,
                                                    labelColor = Color(0xFFE0F2EE)
                                                )
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (strings.isArabic) "ملاحظة: طبقة الخلفية الحالية خصوصية بصرية محلية؛ عزل الأشخاص بالذكاء الاصطناعي يتطلب نموذج ML Kit/MediaPipe إضافي."
                                        else "Note: Current backdrop is a privacy tint overlay; AI person segmentation requires ML Kit/MediaPipe.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFB0BEC5)
                                    )
                                }

                                "translate" -> {
                                    Text(
                                        text = if (strings.isArabic) "الترجمة الفورية للمكالمات" else "Live Call Translation",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                    val langs = listOf("ar" to "العربية", "en" to "English", "fr" to "Français", "tr" to "Türkçe", "es" to "Español")
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(langs) { (code, name) ->
                                            FilterChip(
                                                selected = selectedTranslateLang == code,
                                                onClick = { onSelectTranslateLang?.invoke(code) },
                                                label = { Text(name) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = WaGreenAction,
                                                    selectedLabelColor = Color.White,
                                                    labelColor = Color(0xFFE0F2EE)
                                                )
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (strings.isArabic)
                                            "الترجمة السحابية الفورية غير مفعّلة حاليًا لتجنّب أي رسوم مدفوعة دون موافقة المالك. عند تفعيل خدمة خارجية (مثل Cloud Speech-to-Text + Translation)، تُحسب التكلفة حسب الدقيقة من المزوّد."
                                        else
                                            "Cloud live translation is intentionally disabled to avoid paid charges without Owner approval. Enabling a cloud provider bills per audio minute.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFFFE082)
                                    )
                                }
                            }
                        }
                    }
                }

                // Compact Secondary Feature Pills (Noise Suppression, Quality, Backdrop, Translator)
                if (state.phase == CallPhase.CONNECTED || state.phase == CallPhase.CONNECTING || state.phase == CallPhase.OUTGOING_RINGING) {
                    Row(
                        modifier = Modifier
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CallMiniChip(
                            icon = Icons.Rounded.GraphicEq,
                            label = if (state.noiseSuppressionEnabled) (if (strings.isArabic) "عزل ✓" else "NS On") else (if (strings.isArabic) "عزل" else "NS"),
                            active = state.noiseSuppressionEnabled,
                            onClick = { onToggleNoiseSuppression?.invoke() },
                            tag = "call_noise_suppression_chip"
                        )
                        if (isVideo) {
                            CallMiniChip(
                                icon = Icons.Rounded.HighQuality,
                                label = when (state.videoQuality) {
                                    CallVideoQuality.AUTO -> "Auto"
                                    CallVideoQuality.LOW_240P -> "240p"
                                    CallVideoQuality.MEDIUM_480P -> "480p"
                                    CallVideoQuality.HD_720P -> "720p"
                                },
                                active = activeToolPanel == "quality",
                                onClick = { activeToolPanel = if (activeToolPanel == "quality") null else "quality" },
                                tag = "call_quality_chip"
                            )
                            CallMiniChip(
                                icon = Icons.Rounded.AutoAwesome,
                                label = if (strings.isArabic) "خلفية" else "BG",
                                active = activeToolPanel == "backdrop" || state.virtualBackdrop != VirtualBackdrop.NONE,
                                onClick = { activeToolPanel = if (activeToolPanel == "backdrop") null else "backdrop" },
                                tag = "call_backdrop_chip"
                            )
                        }
                        CallMiniChip(
                            icon = Icons.Rounded.Translate,
                            label = if (strings.isArabic) "ترجمة" else "Sub",
                            active = activeToolPanel == "translate",
                            onClick = { activeToolPanel = if (activeToolPanel == "translate") null else "translate" },
                            tag = "call_translate_chip"
                        )
                    }
                }

                if (!state.hasTurnRelay && state.phase != CallPhase.ENDED && state.phase != CallPhase.FAILED) {
                    Text(
                        text = if (strings.isArabic) "وضع P2P عبر STUN (الشبكات المقيدة تتطلب خادم TURN)"
                        else "STUN P2P mode (restricted carrier NATs require TURN)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.68f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }

                when (state.phase) {
                    CallPhase.FAILED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                        ) {
                            OutlinedButton(
                                onClick = onHangUp,
                                shape = RoundedCornerShape(28.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                modifier = Modifier.height(50.dp).testTag("call_close_failed_button")
                            ) {
                                Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (strings.isArabic) "إغلاق" else "Close", color = Color.White)
                            }
                            if (onRetry != null) {
                                Button(
                                    onClick = onRetry,
                                    shape = RoundedCornerShape(28.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = WaGreenAction, contentColor = Color.White),
                                    modifier = Modifier.height(50.dp).testTag("call_retry_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (strings.isArabic) "إعادة المحاولة" else "Retry", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    CallPhase.INCOMING_RINGING -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(CrimsonDanger)
                                        .clickable(onClick = onReject)
                                        .testTag("call_reject_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.CallEnd, contentDescription = "Decline", tint = Color.White, modifier = Modifier.size(32.dp))
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(if (strings.isArabic) "رفض" else "Decline", color = Color.White, style = MaterialTheme.typography.labelLarge)
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldOnline)
                                        .clickable(onClick = onAccept)
                                        .testTag("call_accept_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                        contentDescription = "Answer",
                                        tint = Color(0xFF062112),
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(if (strings.isArabic) "رد" else "Answer", color = Color.White, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    else -> {
                        Surface(
                            color = Color(0xCC182229),
                            shape = RoundedCornerShape(34.dp),
                            modifier = Modifier.border(0.8.dp, SolidColor(Color(0x38FFFFFF)), RoundedCornerShape(34.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CallControlPill(
                                    icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                    label = "Mute",
                                    active = state.isMuted,
                                    onClick = onToggleMute,
                                    tag = "call_mute_button"
                                )
                                CallControlPill(
                                    icon = if (state.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                    label = "Speaker",
                                    active = state.isSpeakerOn,
                                    onClick = onToggleSpeaker,
                                    tag = "call_speaker_button"
                                )
                                if (isVideo) {
                                    CallControlPill(
                                        icon = if (state.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                        label = "Camera",
                                        active = !state.isCameraEnabled,
                                        onClick = onToggleCamera,
                                        tag = "call_camera_toggle_button"
                                    )
                                    CallControlPill(
                                        icon = Icons.Rounded.Cameraswitch,
                                        label = "Switch",
                                        active = false,
                                        onClick = onSwitchCamera,
                                        tag = "call_camera_switch_button"
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(CrimsonDanger)
                                        .clickable(onClick = onHangUp)
                                        .testTag("call_hangup_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.CallEnd, contentDescription = "End Call", tint = Color.White, modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallMiniChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        color = if (active) WaGreenAction.copy(alpha = 0.88f) else Color(0x88182229),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .border(0.8.dp, if (active) WaGreenBright else Color(0x44FFFFFF), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
        }
    }
}

@Composable
private fun CallControlPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (active) Color.White else Color(0x33FFFFFF))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Color(0xFF0B141A) else Color.White,
            modifier = Modifier.size(24.dp)
        )
    }
}
