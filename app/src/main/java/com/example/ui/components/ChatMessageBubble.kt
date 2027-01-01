package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forward
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.LocalAppStrings
import com.example.data.local.PendingOutgoingEntity
import com.example.data.media.MediaHelper
import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldMuted
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalRysalColors
import com.example.ui.theme.StarMutedAccent

@Composable
fun ChatDateHeaderPill(label: String) {
    val rysal = LocalRysalColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = rysal.datePillBg,
            shape = RoundedCornerShape(14.dp),
            tonalElevation = 1.dp,
            shadowElevation = 1.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = rysal.datePillText,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubbleItem(
    msg: ChatMessage,
    isMine: Boolean,
    isGroup: Boolean,
    isPlaying: Boolean,
    playbackSpeed: Float,
    onPlayToggle: () -> Unit,
    onCycleSpeed: () -> Unit,
    onOpenImage: (String) -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onForward: () -> Unit,
    onPin: () -> Unit,
    onDeleteForMe: () -> Unit,
    onDeleteForAll: () -> Unit,
    onCopy: () -> Unit,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    myUid: String = "",
    onReact: (String) -> Unit = {},
    onOpenReactionsDetail: () -> Unit = {},
    onOpenMoreEmojis: () -> Unit = {},
    onJumpToReply: (String) -> Unit = {},
    onOpenEditHistory: () -> Unit = {},
    showEditHistoryLink: Boolean = true,
    onSuspiciousTap: (title: String, details: String, url: String?) -> Unit = { _, _, _ -> },
    onToggleStar: () -> Unit = {},
    playbackPositionMs: Int = 0,
    playbackDurationMs: Int = 0,
    onSeekTo: (Int) -> Unit = {},
    onOpenAttachment: (ChatMessage) -> Unit = {},
    customOutgoingBg: Color? = null,
    customOutgoingFg: Color? = null,
    customBorder: Color? = null,
    onRemind: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    var menuOpen by remember { mutableStateOf(false) }

    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isMine) 18.dp else 4.dp,
        bottomEnd = if (isMine) 4.dp else 18.dp
    )
    val bubbleBg = if (isMine) (customOutgoingBg ?: rysal.bubbleOutgoing) else rysal.bubbleIncoming
    val textColor = if (isMine) (customOutgoingFg ?: rysal.bubbleOutgoingText) else rysal.bubbleIncomingText
    val borderColor = when {
        msg.pinned -> rysal.accentStrong
        isMine -> (customBorder ?: rysal.bubbleOutgoingBorder)
        else -> rysal.bubbleIncomingBorder
    }
    val isPureImage = msg.messageType == MessageType.IMAGE &&
        !msg.mediaInlineData.isNullOrBlank() &&
        msg.text.isBlank() &&
        !msg.deletedForAll &&
        msg.replyToText.isNullOrBlank() &&
        !msg.forwarded &&
        !(isGroup && !isMine)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) rysal.selectionHighlight else Color.Transparent)
            .clickable(enabled = selectionMode) { onToggleSelect() }
            .padding(vertical = 1.5.dp),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isSelected && isMine) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = rysal.accent,
                    modifier = Modifier.padding(end = 6.dp).size(20.dp)
                )
            }
            Box {
                Surface(
                    modifier = Modifier
                        .widthIn(min = if (msg.messageType == MessageType.VOICE) 235.dp else 72.dp, max = 308.dp)
                        .clip(bubbleShape)
                        .combinedClickable(
                            onClick = {
                                if (selectionMode) {
                                    onToggleSelect()
                                } else if (msg.messageType == MessageType.IMAGE && !msg.mediaInlineData.isNullOrBlank() && !msg.deletedForAll) {
                                    onOpenImage(msg.mediaInlineData)
                                }
                            },
                            onLongClick = {
                                if (!msg.deletedForAll) {
                                    if (selectionMode) onToggleSelect() else menuOpen = true
                                }
                            }
                        )
                        .border(
                            width = if (msg.pinned) 1.4.dp else 0.6.dp,
                            color = borderColor,
                            shape = bubbleShape
                        ),
                color = bubbleBg,
                shape = bubbleShape,
                shadowElevation = if (rysal.isDark) 1.dp else 1.5.dp
            ) {
                if (isPureImage) {
                    val bmp = remember(msg.mediaInlineData) { MediaHelper.decodeBase64Bitmap(msg.mediaInlineData) }
                    Box(modifier = Modifier.padding(4.dp)) {
                        if (bmp != null) {
                            AsyncImage(
                                model = bmp,
                                contentDescription = if (strings.isArabic) "صورة" else "Photo",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Rounded.BrokenImage, null, tint = rysal.bubbleMeta, modifier = Modifier.size(32.dp))
                                    Text(
                                        if (strings.isArabic) "تعذّر عرض الصورة" else "Image unavailable",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = rysal.bubbleMeta
                                    )
                                }
                            }
                        }
                        // Sleek WhatsApp-style floating timestamp scrim over image corner
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0x99000000), Color(0xBB000000))
                                    )
                                )
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (msg.pinned) {
                                Icon(Icons.Rounded.PushPin, null, tint = GoldBright, modifier = Modifier.size(11.dp))
                            }
                            if (msg.isStarredBy(myUid)) {
                                Icon(Icons.Rounded.Star, contentDescription = strings.starredMessages, tint = StarMutedAccent, modifier = Modifier.size(11.dp))
                            }
                            Text(
                                text = formatTimeShort(msg.createdAt?.toDate()),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = Color.White.copy(alpha = 0.92f)
                            )
                            if (isMine) MessageStatusTick(msg.statusEnum, onDarkScrim = true)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.padding(
                            start = 12.dp,
                            end = 12.dp,
                            top = 8.dp,
                            bottom = 6.dp
                        )
                    ) {
                        if (isGroup && !isMine) {
                            Text(
                                text = msg.senderName,
                                color = rysal.accentStrong,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                        if (msg.forwarded) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 3.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Forward,
                                    null,
                                    tint = rysal.bubbleMeta,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (strings.isArabic) "رسالة محوّلة" else "Forwarded",
                                    style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                    color = rysal.bubbleMeta
                                )
                            }
                        }
                        if (!msg.replyToText.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isMine) rysal.chatQuoteBgOutgoing else rysal.chatQuoteBgIncoming)
                                    .clickable {
                                        val targetId = msg.replyToId
                                        if (!targetId.isNullOrBlank()) onJumpToReply(targetId)
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.5.dp)
                                        .height(42.dp)
                                        .background(rysal.accent)
                                )
                                Column(
                                    modifier = Modifier
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                        .weight(1f)
                                ) {
                                    Text(
                                        text = msg.replyToSender.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = rysal.accentStrong,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = msg.replyToText.orEmpty(),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = rysal.bubbleMeta
                                    )
                                }
                            }
                        }

                        when {
                            msg.deletedForAll -> Text(
                                text = strings.deletedForAllText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = rysal.bubbleMeta
                            )

                            msg.messageType == MessageType.VOICE -> {
                                VoiceNoteBubbleContent(
                                    msg = msg,
                                    isPlaying = isPlaying,
                                    playbackSpeed = playbackSpeed,
                                    playbackPositionMs = playbackPositionMs,
                                    playbackDurationMs = playbackDurationMs,
                                    onPlayToggle = onPlayToggle,
                                    onCycleSpeed = onCycleSpeed,
                                    onSeekTo = onSeekTo
                                )
                            }

                            msg.messageType == MessageType.IMAGE && !msg.mediaInlineData.isNullOrBlank() -> {
                                val bmp = remember(msg.mediaInlineData) { MediaHelper.decodeBase64Bitmap(msg.mediaInlineData) }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (bmp != null) {
                                        AsyncImage(
                                            model = bmp,
                                            contentDescription = if (strings.isArabic) "صورة" else "Photo",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(205.dp)
                                                .clip(RoundedCornerShape(12.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(120.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.BrokenImage, null, tint = rysal.bubbleMeta, modifier = Modifier.size(30.dp))
                                        }
                                    }
                                    if (msg.text.isNotBlank()) {
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 21.sp),
                                            color = textColor
                                        )
                                    }
                                }
                            }

                            msg.messageType == MessageType.FILE || msg.messageType == MessageType.VIDEO -> {
                                val ext = remember(msg.attachmentName) {
                                    com.example.data.media.MediaValidation.extractExtension(msg.attachmentName).uppercase()
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isMine) rysal.chatQuoteBgOutgoing else rysal.chatQuoteBgIncoming)
                                        .clickable { if (!selectionMode) onOpenAttachment(msg) else onToggleSelect() }
                                        .padding(10.dp)
                                        .testTag("attachment_card_${msg.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(rysal.accentSoftBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (msg.messageType == MessageType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Description,
                                            contentDescription = null,
                                            tint = rysal.accentStrong,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = msg.attachmentName ?: msg.text,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = textColor,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = buildString {
                                                if (ext.isNotEmpty()) append("$ext • ")
                                                append(MediaHelper.formatFileSize(msg.attachmentSizeBytes ?: 0L))
                                                if (msg.messageType == MessageType.VIDEO && (msg.voiceDurationSec ?: 0L) > 0L) {
                                                    append(" • ${formatVoiceDuration(msg.voiceDurationSec ?: 0L)}")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = rysal.bubbleMeta
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = if (msg.messageType == MessageType.VIDEO) Icons.Rounded.PlayArrow else Icons.Rounded.OpenInNew,
                                        contentDescription = if (strings.isArabic) "فتح المرفق" else "Open attachment",
                                        tint = rysal.accentStrong,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            else -> {
                                val suspiciousLinks = remember(msg.text) {
                                    com.example.data.security.SecurityGuard.analyzeLinksInText(msg.text)
                                }
                                val safePreview = remember(msg.text) {
                                    com.example.data.model.LinkPreviewHelper.firstPreview(msg.text)
                                }
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                                    color = textColor
                                )
                                if (safePreview != null && !msg.deletedForAll) {
                                    Spacer(Modifier.height(6.dp))
                                    SafeLinkPreviewCard(preview = safePreview)
                                }
                                if (suspiciousLinks.isNotEmpty()) {
                                    val first = suspiciousLinks.first()
                                    Spacer(Modifier.height(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = CrimsonDanger.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSuspiciousTap(
                                                    if (strings.isArabic) "تحذير رابط مشبوه" else "Suspicious link warning",
                                                    first.reasons.joinToString("\n• ", prefix = "• "),
                                                    first.url
                                                )
                                            }
                                    ) {
                                        Text(
                                            text = if (strings.isArabic) "⚠️ رابط مشبوه — اضغط للتفاصيل" else "⚠️ Suspicious link — tap for details",
                                            color = CrimsonDanger,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if ((msg.messageType == MessageType.FILE || msg.messageType == MessageType.VIDEO) && !msg.deletedForAll) {
                            val fileRisk = remember(msg.attachmentName) {
                                com.example.data.security.SecurityGuard.analyzeFileName(msg.attachmentName)
                            }
                            if (fileRisk.isDangerous) {
                                Spacer(Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CrimsonDanger.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSuspiciousTap(
                                                if (strings.isArabic) "تحذير ملف خطير" else "Dangerous file warning",
                                                fileRisk.reason.orEmpty(),
                                                null
                                            )
                                        }
                                ) {
                                    Text(
                                        text = "⚠️ ${fileRisk.reason.orEmpty()}",
                                        color = CrimsonDanger,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(3.dp))
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (msg.isAnnouncement) {
                                Text(
                                    text = if (strings.isArabic) "إعلان" else "Notice",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = rysal.accentStrong
                                )
                            }
                            if (msg.expiresAtMs != null && msg.expiresAtMs > 0L) {
                                Text("⏱", fontSize = 10.sp)
                            }
                            if (msg.pinned) {
                                Icon(
                                    Icons.Rounded.PushPin,
                                    null,
                                    tint = rysal.accent,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            if (msg.isStarredBy(myUid) && !msg.deletedForAll) {
                                Icon(
                                    Icons.Rounded.Star,
                                    contentDescription = strings.starredMessages,
                                    tint = StarMutedAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            if (msg.edited) {
                                Text(
                                    text = if (showEditHistoryLink && msg.editHistory.isNotEmpty()) "${strings.editedLabel} ↺" else strings.editedLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontStyle = FontStyle.Italic
                                    ),
                                    color = rysal.accent,
                                    modifier = Modifier.clickable(enabled = showEditHistoryLink && msg.editHistory.isNotEmpty()) {
                                        onOpenEditHistory()
                                    }
                                )
                            }
                            Text(
                                text = formatTimeShort(msg.createdAt?.toDate()),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = rysal.bubbleMeta
                            )
                            if (isMine) MessageStatusTick(msg.statusEnum)
                        }
                    }
                }
            }

            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                // Quick Reaction Strip (single reaction per user per message)
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val myReaction = msg.reactions[myUid]
                    QUICK_REACTION_EMOJIS.take(6).forEach { emoji ->
                        val active = myReaction == emoji
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (active) rysal.accentSoftBg else Color.Transparent)
                                .clickable { menuOpen = false; onReact(emoji) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(emoji, fontSize = 18.sp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { menuOpen = false; onOpenMoreEmojis() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Reply, null, tint = rysal.accent) },
                    text = { Text(if (strings.isArabic) "رد" else "Reply") },
                    onClick = { menuOpen = false; onReply() }
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    text = { Text(if (strings.isArabic) "نسخ" else "Copy") },
                    onClick = { menuOpen = false; onCopy() }
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.Forward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    text = { Text(if (strings.isArabic) "إعادة توجيه" else "Forward") },
                    onClick = { menuOpen = false; onForward() }
                )
                val isStarred = msg.isStarredBy(myUid)
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            null,
                            tint = StarMutedAccent
                        )
                    },
                    text = { Text(if (isStarred) strings.unstarMessage else strings.starMessage) },
                    onClick = { menuOpen = false; onToggleStar() },
                    modifier = Modifier.testTag("msg_menu_star")
                )
                if (onRemind != null && !msg.deletedForAll) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Alarm, null, tint = rysal.accent) },
                        text = { Text(strings.reminderAction) },
                        onClick = { menuOpen = false; onRemind() },
                        modifier = Modifier.testTag("msg_menu_remind")
                    )
                }
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.PushPin, null, tint = rysal.accent) },
                    text = { Text(if (msg.pinned) (if (strings.isArabic) "إلغاء التثبيت" else "Unpin") else (if (strings.isArabic) "تثبيت" else "Pin")) },
                    onClick = { menuOpen = false; onPin() }
                )
                if (isMine && msg.messageType == MessageType.TEXT) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = rysal.accent) },
                        text = { Text(if (strings.isArabic) "تعديل" else "Edit") },
                        onClick = { menuOpen = false; onEdit() }
                    )
                }
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    text = { Text(if (strings.isArabic) "حذف من عندي" else "Delete for me") },
                    onClick = { menuOpen = false; onDeleteForMe() }
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Rounded.CheckCircle, null, tint = rysal.accent) },
                    text = { Text(if (strings.isArabic) "تحديد" else "Select") },
                    onClick = { menuOpen = false; onToggleSelect() }
                )
                if (isMine) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.DeleteForever, null, tint = CrimsonDanger) },
                        text = { Text(if (strings.isArabic) "حذف من الطرفين" else "Delete for everyone", color = CrimsonDanger) },
                        onClick = { menuOpen = false; onDeleteForAll() }
                    )
                }
            }
            }
            if (isSelected && !isMine) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = rysal.accent,
                    modifier = Modifier.padding(start = 6.dp).size(20.dp)
                )
            }
        }
        // Reaction Summary Pills (tap to inspect exact names of reactors)
        if (msg.reactions.isNotEmpty() && !msg.deletedForAll) {
            val counts = remember(msg.reactions) {
                msg.reactions.values.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
            }
            Row(
                modifier = Modifier
                    .padding(top = 2.dp, start = if (isMine) 0.dp else 8.dp, end = if (isMine) 8.dp else 0.dp)
                    .clickable { onOpenReactionsDetail() },
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                counts.forEach { (emoji, count) ->
                    val isMineReact = msg.reactions[myUid] == emoji
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isMineReact) rysal.accentSoftBg else MaterialTheme.colorScheme.surface,
                        shadowElevation = 1.dp,
                        modifier = Modifier.border(
                            0.7.dp,
                            if (isMineReact) rysal.accent else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(12.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(emoji, fontSize = 12.sp)
                            if (count > 1) {
                                Text(
                                    "$count",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                    color = if (isMineReact) rysal.accentStrong else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceNoteBubbleContent(
    msg: ChatMessage,
    isPlaying: Boolean,
    playbackSpeed: Float,
    playbackPositionMs: Int = 0,
    playbackDurationMs: Int = 0,
    onPlayToggle: () -> Unit,
    onCycleSpeed: () -> Unit,
    onSeekTo: (Int) -> Unit = {}
) {
    val rysal = LocalRysalColors.current
    val bars = remember(msg.waveform) {
        val raw = msg.waveform?.take(22)?.ifEmpty { null }
        raw ?: listOf(28L, 52L, 40L, 76L, 64L, 35L, 84L, 58L, 44L, 72L, 48L, 30L, 66L, 80L, 50L, 38L, 62L, 42L)
    }
    val totalMs = if (isPlaying && playbackDurationMs > 0) playbackDurationMs else ((msg.voiceDurationSec ?: 0L) * 1000L).toInt()
    val progressFrac = if (isPlaying && totalMs > 0) (playbackPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPlayToggle) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(rysal.accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeCount = (bars.size * progressFrac).toInt()
                bars.forEachIndexed { idx, h ->
                    val frac = (h.coerceIn(14L, 100L) / 100f)
                    val active = isPlaying && idx <= activeCount
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((6f + frac * 19f).dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (active) rysal.accentStrong
                                else rysal.accent.copy(alpha = if (rysal.isDark) 0.45f else 0.55f)
                            )
                    )
                }
            }
            if (isPlaying && totalMs > 0) {
                Slider(
                    value = playbackPositionMs.toFloat().coerceIn(0f, totalMs.toFloat()),
                    onValueChange = { onSeekTo(it.toInt()) },
                    valueRange = 0f..totalMs.toFloat(),
                    modifier = Modifier.fillMaxWidth().height(20.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = rysal.accentStrong,
                        activeTrackColor = rysal.accentStrong,
                        inactiveTrackColor = rysal.accent.copy(alpha = 0.25f)
                    )
                )
            } else {
                Spacer(Modifier.height(3.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isPlaying && playbackPositionMs > 0) {
                        "${formatVoiceDuration((playbackPositionMs / 1000).toLong())} / ${formatVoiceDuration((totalMs / 1000).toLong())}"
                    } else {
                        formatVoiceDuration(msg.voiceDurationSec ?: 0L)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = rysal.bubbleMeta
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = rysal.accentSoftBg,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onCycleSpeed)
                ) {
                    Text(
                        text = if (playbackSpeed == 1.0f) "1x" else "${playbackSpeed}x",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = rysal.accentStrong,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PendingMessageBubble(pending: PendingOutgoingEntity, onRetry: () -> Unit) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalAlignment = Alignment.End) {
        Surface(
            modifier = Modifier
                .widthIn(max = 285.dp)
                .border(0.8.dp, if (pending.failed) CrimsonDanger else rysal.accent.copy(alpha = 0.4f), shape),
            shape = shape,
            color = rysal.bubbleOutgoing.copy(alpha = 0.72f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pending.text.ifBlank { pending.attachmentName ?: "رسالة محفوظة" },
                        color = rysal.bubbleOutgoingText,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = strings.offlineQueued,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pending.failed) CrimsonDanger else rysal.accentStrong
                    )
                }
                IconButton(onClick = onRetry) {
                    Icon(Icons.Rounded.Refresh, contentDescription = strings.retrySend, tint = rysal.accentStrong)
                }
            }
        }
    }
}

fun formatVoiceDuration(sec: Long): String {
    val m = sec / 60
    val s = sec % 60
    return String.format("%d:%02d", m, s)
}
