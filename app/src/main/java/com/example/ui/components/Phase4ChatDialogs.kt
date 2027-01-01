package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.LocalAppStrings
import com.example.data.local.MessageReminderEntity
import com.example.data.media.NotificationHelper
import com.example.data.model.ChatBubblePreset
import com.example.data.model.ChatCustomization
import com.example.data.model.ChatSearchDateFilter
import com.example.data.model.ChatSearchFilter
import com.example.data.model.ChatSearchTypeFilter
import com.example.data.model.ChatWallpaperPreset
import com.example.data.model.LinkPreviewData
import com.example.data.model.RysalTouchPresets
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalRysalColors
import com.example.ui.theme.StarMutedAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 1. UNREAD DIVIDER PILL
 * A gentle, non-intrusive separator between previously read and new unread messages.
 */
@Composable
fun UnreadDividerPill(
    modifier: Modifier = Modifier,
    label: String? = null
) {
    val rysal = LocalRysalColors.current
    val strings = LocalAppStrings.current
    val text = label ?: strings.unreadDividerLabel

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = rysal.unreadDividerBg.copy(alpha = 0.55f),
            thickness = 1.dp
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = rysal.unreadDividerBg,
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .testTag("unread_divider_pill")
        ) {
            Text(
                text = text,
                color = rysal.unreadDividerText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                ),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = rysal.unreadDividerBg.copy(alpha = 0.55f),
            thickness = 1.dp
        )
    }
}

/**
 * 2. MESSAGE OF THE DAY BANNER
 * Pinned daily note/announcement banner inside a conversation (separate from pinned messages).
 */
@Composable
fun MessageOfTheDayBanner(
    text: String,
    authorName: String,
    canEdit: Boolean,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (text.isBlank()) return
    val rysal = LocalRysalColors.current
    val strings = LocalAppStrings.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("motd_banner"),
        shape = RoundedCornerShape(14.dp),
        color = rysal.motdBannerBg,
        tonalElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, rysal.motdBannerText.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(rysal.motdBannerText.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WbSunny,
                    contentDescription = strings.motdTitle,
                    tint = rysal.motdBannerText,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = strings.motdTitle,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = rysal.motdBannerText
                    )
                    if (authorName.isNotBlank()) {
                        Text(
                            text = " • $authorName",
                            style = MaterialTheme.typography.labelSmall,
                            color = rysal.motdBannerText.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = rysal.motdBannerText,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (canEdit) {
                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("edit_motd_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = strings.editUsername,
                        tint = rysal.motdBannerText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * 3. MESSAGE OF THE DAY EDITOR DIALOG
 */
@Composable
fun MessageOfTheDayEditorDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    var text by remember { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.motdTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    text = strings.setMotdHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 240) text = it },
                    placeholder = { Text(strings.setMotdHint) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("motd_input_field"),
                    maxLines = 4,
                    supportingText = {
                        Text("${text.length} / 240", modifier = Modifier.fillMaxWidth())
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text.trim()) },
                modifier = Modifier.testTag("save_motd_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            Row {
                if (initialText.isNotBlank()) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_motd_button")
                    ) {
                        Text(strings.deleteMotd, color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(strings.cancel)
                }
            }
        }
    )
}

/**
 * 4. PER-CHAT CUSTOMIZATION DIALOG (WALLPAPERS + BUBBLE PALETTES + LIVE PREVIEW)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatCustomizationDialog(
    currentCustomization: ChatCustomization,
    onDismiss: () -> Unit,
    onSave: (ChatCustomization) -> Unit,
    onResetDefault: () -> Unit
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    var selectedWallpaper by remember { mutableStateOf(currentCustomization.wallpaperId) }
    var selectedBubble by remember { mutableStateOf(currentCustomization.bubbleId) }

    val wpPreset = RysalTouchPresets.wallpaperById(selectedWallpaper)
    val bbPreset = RysalTouchPresets.bubbleById(selectedBubble)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = null,
                    tint = rysal.accent,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.customizeChat, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Live Mini-Preview
                Text(
                    text = "معاينة مباشرة",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(wpPreset.bgColor(rysal.isDark))
                        .border(1.dp, wpPreset.patternAccent(rysal.isDark), RoundedCornerShape(12.dp))
                        .padding(8.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Incoming sample
                        Surface(
                            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 12.dp),
                            color = rysal.bubbleIncoming,
                            border = androidx.compose.foundation.BorderStroke(1.dp, rysal.bubbleIncomingBorder),
                            modifier = Modifier.widthIn(max = 200.dp)
                        ) {
                            Text(
                                text = "مرحبًا بك في RYSAL",
                                color = rysal.bubbleIncomingText,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        // Outgoing sample with custom bubble
                        Surface(
                            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 4.dp, bottomEnd = 12.dp, bottomStart = 12.dp),
                            color = bbPreset.outgoingBg(rysal.isDark),
                            border = androidx.compose.foundation.BorderStroke(1.dp, bbPreset.border(rysal.isDark)),
                            modifier = Modifier
                                .align(Alignment.End)
                                .widthIn(max = 200.dp)
                        ) {
                            Text(
                                text = "تصميم هادئ ومريح للعين 🌿",
                                color = bbPreset.outgoingFg(rysal.isDark),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))

                // Wallpaper selector
                Text(
                    text = strings.wallpaperTitle,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RysalTouchPresets.wallpapers.forEach { wp ->
                        val isSelected = wp.id == selectedWallpaper
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedWallpaper = wp.id },
                            label = { Text(if (strings.isArabic) wp.labelAr else wp.labelEn, fontSize = 12.sp) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(wp.bgColor(rysal.isDark))
                                        .border(1.dp, wp.patternAccent(rysal.isDark), CircleShape)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = rysal.accentSoftBg,
                                selectedLabelColor = rysal.accent
                            ),
                            modifier = Modifier.testTag("wp_${wp.id}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))

                // Bubble Palette selector
                Text(
                    text = strings.bubbleStyleTitle,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RysalTouchPresets.bubbles.forEach { bb ->
                        val isSelected = bb.id == selectedBubble
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedBubble = bb.id },
                            label = { Text(if (strings.isArabic) bb.labelAr else bb.labelEn, fontSize = 12.sp) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(bb.outgoingBg(rysal.isDark))
                                        .border(1.dp, bb.border(rysal.isDark), CircleShape)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = rysal.accentSoftBg,
                                selectedLabelColor = rysal.accent
                            ),
                            modifier = Modifier.testTag("bb_${bb.id}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(ChatCustomization(wallpaperId = selectedWallpaper, bubbleId = selectedBubble))
                },
                modifier = Modifier.testTag("save_customization_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onResetDefault,
                    modifier = Modifier.testTag("reset_default_customization_button")
                ) {
                    Text(strings.restoreDefaultTheme)
                }
                TextButton(onClick = onDismiss) {
                    Text(strings.cancel)
                }
            }
        }
    )
}

/**
 * 5. SAFE LINK PREVIEW CARD
 * Displays structured link preview information (domain, scheme, safety checks)
 * without performing any external network requests.
 */
@Composable
fun SafeLinkPreviewCard(
    preview: LinkPreviewData,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val rysal = LocalRysalColors.current
    val strings = LocalAppStrings.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(preview.normalizedUrl)).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                }
            }
            .testTag("safe_link_preview_card"),
        shape = RoundedCornerShape(10.dp),
        color = rysal.linkPreviewBg,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (preview.isSuspicious) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            else rysal.dividerSubtle
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (preview.isHttps) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = null,
                    tint = if (preview.isHttps) rysal.accent else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = preview.domain,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
            if (preview.pathSnippet.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = preview.pathSnippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (preview.isSuspicious) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = strings.linkSafetyWarningTitle,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = preview.warnings.firstOrNull() ?: strings.linkSafetyWarningTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * 6. ADVANCED IN-CHAT SEARCH BAR
 * Filter messages by text, type (text, image, video, file, voice, starred),
 * date range, and sender, with jump-to-message navigation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RysalAdvancedSearchBar(
    filter: ChatSearchFilter,
    matchCount: Int,
    onFilterChange: (ChatSearchFilter) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rysal = LocalRysalColors.current
    val strings = LocalAppStrings.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("advanced_search_bar"),
        color = rysal.headerBarBg,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_search_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.close,
                        tint = rysal.headerBarFg
                    )
                }
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { onFilterChange(filter.copy(query = it)) },
                    placeholder = { Text(strings.searchInChat, color = rysal.headerBarSub) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("search_query_input"),
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = rysal.headerBarSub
                        )
                    },
                    trailingIcon = {
                        if (filter.query.isNotBlank()) {
                            IconButton(
                                onClick = { onFilterChange(filter.copy(query = "")) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = strings.cancel,
                                    tint = rysal.headerBarSub
                                )
                            }
                        }
                    }
                )
                if (filter.isActive) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = rysal.accentSoftBg,
                        modifier = Modifier.padding(start = 4.dp)
                    ) {
                        Text(
                            text = "$matchCount",
                            color = rysal.accent,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Type filter chips row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    ChatSearchTypeFilter.ALL to strings.filterAll,
                    ChatSearchTypeFilter.TEXT to strings.filterText,
                    ChatSearchTypeFilter.IMAGE to strings.filterImages,
                    ChatSearchTypeFilter.VIDEO to strings.filterVideos,
                    ChatSearchTypeFilter.FILE to strings.filterFiles,
                    ChatSearchTypeFilter.VOICE to strings.filterVoice,
                    ChatSearchTypeFilter.STARRED to strings.filterStarred
                ).forEach { (t, label) ->
                    val isSel = filter.type == t
                    FilterChip(
                        selected = isSel,
                        onClick = { onFilterChange(filter.copy(type = t)) },
                        label = { Text(label, fontSize = 11.sp) },
                        modifier = Modifier.testTag("filter_type_${t.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Date filter chips row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    ChatSearchDateFilter.ANY to strings.filterDateAny,
                    ChatSearchDateFilter.TODAY to strings.filterDateToday,
                    ChatSearchDateFilter.LAST_7_DAYS to strings.filterDateWeek,
                    ChatSearchDateFilter.LAST_30_DAYS to strings.filterDateMonth
                ).forEach { (d, label) ->
                    val isSel = filter.date == d
                    FilterChip(
                        selected = isSel,
                        onClick = { onFilterChange(filter.copy(date = d)) },
                        label = { Text(label, fontSize = 11.sp) },
                        modifier = Modifier.testTag("filter_date_${d.name.lowercase()}")
                    )
                }
            }
        }
    }
}

/**
 * 7. MESSAGE REMINDER CREATION DIALOG
 */
@Composable
fun MessageReminderEditorDialog(
    messageSnippet: String,
    onDismiss: () -> Unit,
    onSave: (note: String, triggerAtMs: Long) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var note by remember { mutableStateOf("") }
    var selectedOffsetMinutes by remember { mutableStateOf(60L) } // default: in 1 hour

    val notificationsAllowed = remember { NotificationHelper.canDeliverNotifications(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.setReminderTitle, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!notificationsAllowed) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "تنبيه: إشعارات النظام للتطبيق معطلة، لن تتمكن من استلام التنبيه إلا بعد تفعيل الإشعارات.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                Text(
                    text = "الرسالة: \"${messageSnippet.take(60)}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 160) note = it },
                    placeholder = { Text("ملاحظة للتذكير (اختياري)...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reminder_note_input"),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "الموعد:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        15L to "بعد 15 دقيقة",
                        60L to "بعد ساعة",
                        180L to "بعد 3 ساعات",
                        1440L to "غدًا في نفس الوقت"
                    ).forEach { (mins, label) ->
                        val isSel = selectedOffsetMinutes == mins
                        FilterChip(
                            selected = isSel,
                            onClick = { selectedOffsetMinutes = mins },
                            label = { Text(label, fontSize = 11.sp) },
                            modifier = Modifier.testTag("reminder_time_${mins}m")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val triggerMs = System.currentTimeMillis() + (selectedOffsetMinutes * 60_000L)
                    onSave(note.trim(), triggerMs)
                },
                modifier = Modifier.testTag("save_reminder_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

/**
 * 8. UPCOMING REMINDERS DIALOG
 */
@Composable
fun UpcomingRemindersDialog(
    reminders: List<MessageReminderEntity>,
    onDismiss: () -> Unit,
    onDelete: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    val df = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Alarm,
                    contentDescription = null,
                    tint = rysal.accent,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.upcomingReminders, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            if (reminders.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.noUpcomingReminders,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 350.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    reminders.forEach { r ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reminder_item_${r.id}"),
                            colors = CardDefaults.cardColors(
                                containerColor = rysal.chatQuoteBgIncoming
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = r.conversationTitle.ifBlank { "RYSAL" },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (r.note.isNotBlank()) {
                                        Text(
                                            text = r.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = rysal.accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = r.messageSnippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = df.format(Date(r.triggerAtMs)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                                IconButton(
                                    onClick = { onDelete(r.id) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("delete_reminder_${r.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = strings.delete,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.close)
            }
        }
    )
}
