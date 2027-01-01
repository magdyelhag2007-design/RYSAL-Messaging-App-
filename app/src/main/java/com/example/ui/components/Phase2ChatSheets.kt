package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.LocalAppStrings
import com.example.data.media.MediaHelper
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import com.example.data.security.SecurityGuard
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.LocalRysalColors
import com.example.ui.theme.WaGreenAction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val QUICK_REACTION_EMOJIS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏", "🔥", "👏")
val EXTENDED_REACTION_EMOJIS = listOf(
    "👍", "❤️", "😂", "😮", "😢", "🙏", "🔥", "👏",
    "🎉", "💯", "😍", "🤔", "🤝", "👌", "✨", "🌟",
    "😎", "🥳", "😅", "🤯", "💪", "✅", "❌", "⭐",
    "🌹", "💎", "🏆", "🫶", "🫡", "😴", "🤍", "💚"
)

@Composable
fun ReactionDetailsDialog(
    msg: ChatMessage,
    myUid: String,
    onSelectEmoji: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val grouped = remember(msg.reactions, msg.reactionNames) {
        msg.reactions.entries
            .groupBy({ it.value }, { entry -> msg.reactionNames[entry.key].orEmpty().ifBlank { "عضو" } to (entry.key == myUid) })
            .entries.sortedByDescending { it.value.size }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (strings.isArabic) "التفاعلات على الرسالة (${msg.reactions.size})" else "Reactions (${msg.reactions.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (grouped.isEmpty()) {
                    Text(if (strings.isArabic) "لا توجد تفاعلات بعد" else "No reactions yet")
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        grouped.forEach { (emoji, people) ->
                            item(key = emoji) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("$emoji  (${people.size})", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                            val mineHere = people.any { it.second }
                                            if (mineHere) {
                                                TextButton(onClick = { onSelectEmoji(emoji); onDismiss() }) {
                                                    Text(if (strings.isArabic) "إلغاء تفاعلي" else "Remove", color = CrimsonDanger)
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        people.forEach { (name, isMe) ->
                                            Text(
                                                text = if (isMe) (if (strings.isArabic) "• $name (أنت)" else "• $name (You)") else "• $name",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
fun FullEmojiPickerDialog(
    currentEmoji: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (strings.isArabic) "اختر تفاعلًا (تفاعل واحد لكل رسالة)" else "Choose one reaction") },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                modifier = Modifier.height(220.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(EXTENDED_REACTION_EMOJIS) { emoji ->
                    val selected = emoji == currentEmoji
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (selected) WaGreenAction.copy(alpha = 0.25f) else Color.Transparent)
                            .border(
                                width = if (selected) 1.5.dp else 0.dp,
                                color = if (selected) WaGreenAction else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { onSelect(emoji); onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(emoji, fontSize = 22.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
fun PinnedMessagesDialog(
    pinnedMessages: List<ChatMessage>,
    onJumpToMessage: (String) -> Unit,
    onUnpin: (ChatMessage) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.PushPin, null, tint = WaGreenAction) },
        title = {
            Text(
                if (strings.isArabic) "الرسائل المثبتة (${pinnedMessages.size})"
                else "Pinned Messages (${pinnedMessages.size})"
            )
        },
        text = {
            if (pinnedMessages.isEmpty()) {
                Text(if (strings.isArabic) "لا توجد رسائل مثبتة" else "No pinned messages")
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(pinnedMessages, key = { it.id }) { m ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToMessage(m.id); onDismiss() }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.senderName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = WaGreenAction)
                                    Text(
                                        text = when (m.messageType) {
                                            MessageType.VOICE -> "رسالة صوتية"
                                            MessageType.IMAGE -> "صورة"
                                            MessageType.VIDEO -> "فيديو"
                                            MessageType.FILE -> m.attachmentName ?: "ملف"
                                            else -> m.text
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                TextButton(onClick = { onUnpin(m) }) {
                                    Text(if (strings.isArabic) "فك" else "Unpin", color = CrimsonDanger)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings.close) } }
    )
}

@Composable
fun EditHistoryDialog(
    msg: ChatMessage,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.History, null, tint = WaGreenAction) },
        title = { Text(if (strings.isArabic) "سجل التعديلات" else "Edit History") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (strings.isArabic) "النسخة الحالية:" else "Current version:",
                    style = MaterialTheme.typography.labelSmall,
                    color = WaGreenAction,
                    fontWeight = FontWeight.Bold
                )
                Surface(shape = RoundedCornerShape(10.dp), color = WaGreenAction.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                    Text(msg.text, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                }
                if (msg.editHistory.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        if (strings.isArabic) "النسخ السابقة (${msg.editHistory.size}):" else "Previous versions:",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(msg.editHistory.reversed()) { old ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(old, modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                } else {
                    Text(
                        if (strings.isArabic) "لا توجد نسخ سابقة محفوظة لهذه الرسالة." else "No older revisions stored.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings.close) } }
    )
}

@Composable
fun DisappearingTimerDialog(
    currentTtlSec: Long,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val options = listOf(
        0L to (if (strings.isArabic) "إيقاف الرسائل المؤقتة" else "Off"),
        3600L to (if (strings.isArabic) "ساعة واحدة" else "1 Hour"),
        86400L to (if (strings.isArabic) "24 ساعة" else "24 Hours"),
        604800L to (if (strings.isArabic) "7 أيام" else "7 Days"),
        2592000L to (if (strings.isArabic) "30 يومًا" else "30 Days")
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Timer, null, tint = WaGreenAction) },
        title = { Text(if (strings.isArabic) "الرسائل المؤقتة" else "Disappearing Messages") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (strings.isArabic) "يُزامن الإعداد تلقائيًا بين الطرفين؛ تختفي الرسائل الجديدة تلقائيًا بعد المدة المختارة."
                    else "Synced across both sides; new messages auto-expire after the selected time.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(4.dp))
                options.forEach { (sec, label) ->
                    val selected = sec == currentTtlSec
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) WaGreenAction.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(if (selected) 1.dp else 0.dp, if (selected) WaGreenAction else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable { onSelect(sec); onDismiss() }
                    ) {
                        Text(
                            text = if (selected) "✓  $label" else label,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) WaGreenAction else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings.close) } }
    )
}

@Composable
fun MuteDurationDialog(
    isCurrentlyMuted: Boolean,
    onSelectUntilMs: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val now = System.currentTimeMillis()
    val hour = 3600_000L
    val opts = listOf(
        (now + hour) to (if (strings.isArabic) "ساعة واحدة" else "1 Hour"),
        (now + 8 * hour) to (if (strings.isArabic) "8 ساعات" else "8 Hours"),
        (now + 24 * hour) to (if (strings.isArabic) "يوم واحد" else "1 Day"),
        (now + 7 * 24 * hour) to (if (strings.isArabic) "أسبوع واحد" else "1 Week"),
        Long.MAX_VALUE to (if (strings.isArabic) "دائمًا" else "Always")
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.NotificationsOff, null, tint = WaGreenAction) },
        title = { Text(if (strings.isArabic) "كتم الإشعارات مؤقتًا" else "Mute Notifications") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                opts.forEach { (until, label) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth().clickable { onSelectUntilMs(until); onDismiss() }
                    ) {
                        Text(label, modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp))
                    }
                }
                if (isCurrentlyMuted) {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { onSelectUntilMs(null); onDismiss() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (strings.isArabic) "إلغاء الكتم" else "Unmute")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun ChatMediaHubDialog(
    messages: List<ChatMessage>,
    onOpenImage: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenAttachment: (ChatMessage) -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val uriHandler = LocalUriHandler.current
    var tab by remember { mutableIntStateOf(0) }
    val images = remember(messages) { messages.filter { it.messageType == MessageType.IMAGE && !it.mediaInlineData.isNullOrBlank() && !it.deletedForAll } }
    val videos = remember(messages) { messages.filter { it.messageType == MessageType.VIDEO && !it.deletedForAll } }
    val files = remember(messages) { messages.filter { it.messageType == MessageType.FILE && !it.deletedForAll } }
    val links = remember(messages) {
        messages.filter { !it.deletedForAll }.flatMap { m ->
            SecurityGuard.extractUrls(m.text).map { url -> url to m.senderName }
        }.distinctBy { it.first }
    }
    var suspiciousUrlConfirm by remember { mutableStateOf<Pair<String, List<String>>?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (strings.isArabic) "الوسائط والملفات والروابط" else "Media, Files & Links") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 390.dp)) {
                val titles = if (strings.isArabic) listOf("الصور (${images.size})", "فيديو (${videos.size})", "ملفات (${files.size})", "روابط (${links.size})")
                else listOf("Images (${images.size})", "Video (${videos.size})", "Files (${files.size})", "Links (${links.size})")
                SecondaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                    titles.forEachIndexed { idx, t ->
                        Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(t, maxLines = 1) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                when (tab) {
                    0 -> if (images.isEmpty()) Text(if (strings.isArabic) "لا توجد صور" else "No images") else {
                        LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(images, key = { it.id }) { m ->
                                val bmp = remember(m.mediaInlineData) { MediaHelper.decodeBase64Bitmap(m.mediaInlineData) }
                                if (bmp != null) {
                                    AsyncImage(
                                        model = bmp,
                                        contentDescription = "Photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.height(82.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpenImage(m.mediaInlineData!!) }
                                    )
                                }
                            }
                        }
                    }
                    1 -> if (videos.isEmpty()) Text(if (strings.isArabic) "لا توجد فيديوهات" else "No videos") else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(videos, key = { it.id }) { m ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenAttachment(m) }
                                ) {
                                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Videocam, null, tint = WaGreenAction)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(m.attachmentName ?: "video", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(MediaHelper.formatFileSize(m.attachmentSizeBytes ?: 0L), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    2 -> if (files.isEmpty()) Text(if (strings.isArabic) "لا توجد ملفات" else "No files") else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(files, key = { it.id }) { m ->
                                val check = remember(m.attachmentName) { SecurityGuard.analyzeFileName(m.attachmentName) }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenAttachment(m) }
                                ) {
                                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(if (check.isDangerous) Icons.Rounded.Warning else Icons.Rounded.Description, null, tint = if (check.isDangerous) CrimsonDanger else WaGreenAction)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(m.attachmentName ?: "file", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                if (check.isDangerous) check.reason.orEmpty() else MediaHelper.formatFileSize(m.attachmentSizeBytes ?: 0L),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (check.isDangerous) CrimsonDanger else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> if (links.isEmpty()) Text(if (strings.isArabic) "لا توجد روابط" else "No links") else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(links, key = { it.first }) { (url, sender) ->
                                val report = remember(url) { SecurityGuard.analyzeUrl(url) }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (report.isSuspicious) CrimsonDanger.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        if (report.isSuspicious) {
                                            suspiciousUrlConfirm = url to report.reasons
                                        } else {
                                            runCatching { uriHandler.openUri(if (url.startsWith("http", true)) url else "https://$url") }
                                        }
                                    }
                                ) {
                                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(if (report.isSuspicious) Icons.Rounded.Warning else Icons.Rounded.Link, null, tint = if (report.isSuspicious) CrimsonDanger else WaGreenAction)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(url, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                if (report.isSuspicious) report.reasons.firstOrNull().orEmpty() else sender,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (report.isSuspicious) CrimsonDanger else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings.close) } }
    )

    suspiciousUrlConfirm?.let { (url, reasons) ->
        SecurityWarningDialog(
            title = if (strings.isArabic) "تحذير رابط مشبوه" else "Suspicious Link Warning",
            details = reasons.joinToString("\n• ", prefix = "• "),
            onProceed = {
                suspiciousUrlConfirm = null
                runCatching { uriHandler.openUri(if (url.startsWith("http", true)) url else "https://$url") }
            },
            onDismiss = { suspiciousUrlConfirm = null }
        )
    }
}

@Composable
fun CallScheduleDialog(
    onSubmit: (scheduledAtMs: Long, type: CallType, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var callType by remember { mutableStateOf(CallType.AUDIO) }
    var note by remember { mutableStateOf("") }
    val now = System.currentTimeMillis()
    val presets = listOf(
        (now + 3600_000L) to (if (strings.isArabic) "بعد ساعة" else "In 1 hour"),
        (now + 3 * 3600_000L) to (if (strings.isArabic) "بعد 3 ساعات" else "In 3 hours"),
        (now + 12 * 3600_000L) to (if (strings.isArabic) "بعد 12 ساعة" else "In 12 hours"),
        (now + 24 * 3600_000L) to (if (strings.isArabic) "غدًا نفس الوقت" else "Tomorrow")
    )
    var selectedIdx by remember { mutableIntStateOf(0) }
    val fmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Schedule, null, tint = WaGreenAction) },
        title = { Text(if (strings.isArabic) "طلب تحديد موعد مكالمة" else "Schedule a Call") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = callType == CallType.AUDIO,
                        onClick = { callType = CallType.AUDIO },
                        leadingIcon = { Icon(Icons.Rounded.Call, null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (strings.isArabic) "صوتية" else "Audio") }
                    )
                    FilterChip(
                        selected = callType == CallType.VIDEO,
                        onClick = { callType = CallType.VIDEO },
                        leadingIcon = { Icon(Icons.Rounded.Videocam, null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (strings.isArabic) "فيديو" else "Video") }
                    )
                }
                presets.forEachIndexed { idx, (ts, label) ->
                    val sel = idx == selectedIdx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (sel) WaGreenAction.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth().clickable { selectedIdx = idx }
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                            Text(fmt.format(Date(ts)), style = MaterialTheme.typography.labelSmall, color = WaGreenAction)
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text(if (strings.isArabic) "ملاحظة (اختياري)" else "Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(presets[selectedIdx].first, callType, note)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = WaGreenAction, contentColor = Color.White)
            ) {
                Text(if (strings.isArabic) "إرسال الموعد" else "Propose")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun SecurityWarningDialog(
    title: String,
    details: String,
    onProceed: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Warning, null, tint = CrimsonDanger) },
        title = { Text(title, color = CrimsonDanger, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (strings.isArabic) "رصد نظام الحماية مؤشرات قد تكون خطرة:"
                    else "RYSAL safety scan flagged potential risks:",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(shape = RoundedCornerShape(10.dp), color = CrimsonDanger.copy(alpha = 0.08f), modifier = Modifier.fillMaxWidth()) {
                    Text(details, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onProceed) {
                Text(if (strings.isArabic) "متابعة على مسؤوليتي" else "Open anyway", color = CrimsonDanger)
            }
        },
        dismissButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = WaGreenAction, contentColor = Color.White)) {
                Text(if (strings.isArabic) "إلغاء (موصى به)" else "Cancel (Safe)")
            }
        }
    )
}
