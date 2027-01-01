package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import com.example.RysalApplication
import com.example.data.local.MessageReminderEntity
import com.example.ui.components.UpcomingRemindersDialog
import com.example.ui.theme.StarMutedAccent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.LocalAppStrings
import com.example.data.local.AppPreferences
import com.example.data.local.StorageManager
import com.example.data.local.StorageReport
import com.example.data.local.ThemeMode
import com.example.data.media.MediaHelper
import com.example.data.model.AppRelease
import com.example.data.model.ContactEntry
import com.example.data.model.PrivacyLevel
import com.example.data.model.UserProfile
import com.example.data.model.UserSession
import com.example.ui.components.ChangeUsernameDialog
import com.example.ui.components.FilterPillChip
import com.example.ui.components.LuxuryAvatar
import com.example.ui.components.OriginalOwnerLabel
import com.example.ui.components.RysalGoldButton
import com.example.ui.components.VerifiedBlueTick
import com.example.ui.components.formatDateTimeFull
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.LocalRysalColors
import com.example.ui.theme.TealBadge
import com.example.ui.theme.VioletBadge
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    me: UserProfile,
    isVerifiedOwner: Boolean = false,
    isBlueVerified: Boolean = false,
    prefs: AppPreferences,
    sessions: List<UserSession>,
    activeReleases: List<AppRelease>,
    currentVersionCode: Long,
    onUpdateProfile: (displayName: String, bio: String, avatarInline: String?) -> Unit,
    onUpdatePrivacy: (PrivacyLevel, PrivacyLevel, PrivacyLevel) -> Unit,
    onChangeTheme: (ThemeMode) -> Unit,
    onChangeLanguage: (String) -> Unit,
    onRevokeOtherSessions: () -> Unit,
    onOpenOwnerPanel: () -> Unit,
    onSignOut: () -> Unit,
    contacts: List<ContactEntry> = emptyList(),
    onUpdateAdvancedPrivacy: ((
        lastSeen: PrivacyLevel,
        lastSeenAllowUids: List<String>,
        photo: PrivacyLevel,
        photoAllowUids: List<String>,
        stories: PrivacyLevel,
        storiesAllowUids: List<String>,
        messages: PrivacyLevel,
        groups: PrivacyLevel,
        showEditHistory: Boolean
    ) -> Unit)? = null,
    onRevokeSingleSession: ((String) -> Unit)? = null,
    onToggleNotificationCategory: ((category: String, enabled: Boolean) -> Unit)? = null,
    onToggleCompressImages: ((Boolean) -> Unit)? = null,
    onToggleLowDataMode: ((Boolean) -> Unit)? = null,
    onToggleQuickReplies: ((Boolean) -> Unit)? = null,
    onExportEncryptedBackup: (suspend (passphrase: String) -> Result<String>)? = null,
    onImportEncryptedBackup: (suspend (passphrase: String, json: String) -> Result<String>)? = null,
    onNotify: ((String) -> Unit)? = null,
    profileOwnerUid: String = me.uid,
    onChangeUsername: (suspend (String) -> Result<String>)? = null,
    starredCount: Int = 0,
    onOpenStarred: (() -> Unit)? = null,
    allReminders: List<MessageReminderEntity> = emptyList(),
    onCancelReminder: ((String) -> Unit)? = null,
    onToggleReduceMotion: ((Boolean) -> Unit)? = null,
    onToggleChatSounds: ((Boolean) -> Unit)? = null,
    onToggleReactionEffects: ((Boolean) -> Unit)? = null,
    onToggleShowTypingIndicator: ((Boolean) -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    val context = LocalContext.current
    val app = context.applicationContext as? RysalApplication
    val scope = rememberCoroutineScope()
    val canEditUsername = profileOwnerUid == me.uid && onChangeUsername != null
    var showEditProfile by remember { mutableStateOf(false) }
    var showChangeUsername by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showSessions by remember { mutableStateOf(false) }
    var showUpdates by remember { mutableStateOf(false) }
    var showNotifCats by remember { mutableStateOf(false) }
    var showDataPrefs by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var showStorage by remember { mutableStateOf(false) }
    var showUpcomingReminders by remember { mutableStateOf(false) }

    val latestRelease = activeReleases.firstOrNull()
    val hasUpdate = latestRelease != null && latestRelease.versionCode > currentVersionCode

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = strings.tabSettings,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        // WhatsApp-style Profile Hero Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { showEditProfile = true }
                    .border(0.8.dp, rysal.accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp)),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LuxuryAvatar(
                        name = me.displayName,
                        size = 66.dp,
                        isOwnerBadge = isVerifiedOwner,
                        avatarBase64 = me.avatarInline
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (isVerifiedOwner) {
                            OriginalOwnerLabel(label = if (strings.isArabic) "المالك الأصلي" else "Original Owner")
                            Spacer(Modifier.height(4.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = me.displayName,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isVerifiedOwner || isBlueVerified) {
                                VerifiedBlueTick(size = 19.dp)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "@${me.username}",
                                color = rysal.accentStrong,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            if (canEditUsername) {
                                IconButton(
                                    onClick = { showChangeUsername = true },
                                    modifier = Modifier.testTag("view_mode_edit_username_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AlternateEmail,
                                        contentDescription = strings.editUsername,
                                        tint = rysal.accentStrong,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        if (me.bio.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = me.bio,
                                style = MaterialTheme.typography.bodySmall,
                                color = rysal.bubbleMeta,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = { showEditProfile = true }) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(rysal.accentSoftBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit profile", tint = rysal.accentStrong, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // SOLE OWNER ADMIN CONSOLE BUTTON — strictly hidden for ALL non-owners!
        if (isVerifiedOwner) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.5.dp, rysal.accent, RoundedCornerShape(20.dp))
                        .clickable { onOpenOwnerPanel() }
                        .testTag("open_owner_panel_button"),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(rysal.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, null, tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.ownerPanel, style = MaterialTheme.typography.titleMedium, color = rysal.accentStrong, fontWeight = FontWeight.Bold)
                            Text(
                                if (strings.isArabic) "الإحصائيات • المستخدمون • التوثيق • المجموعات • المكالمات • التحديثات"
                                else "Analytics • Users • Verify • Groups • Calls • Releases",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = rysal.accentStrong)
                    }
                }
            }
        }

        // Instant Segmented Theme Selector (Dark / AMOLED / Light)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = strings.themeTitle,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = rysal.accentStrong,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeModeTile(
                            label = if (strings.isArabic) "داكن" else "Dark",
                            icon = Icons.Rounded.DarkMode,
                            selected = prefs.themeMode == ThemeMode.OBSIDIAN_GOLD,
                            onClick = { onChangeTheme(ThemeMode.OBSIDIAN_GOLD) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeModeTile(
                            label = "AMOLED",
                            icon = Icons.Rounded.Contrast,
                            selected = prefs.themeMode == ThemeMode.ROYAL_AMOLED,
                            onClick = { onChangeTheme(ThemeMode.ROYAL_AMOLED) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeModeTile(
                            label = if (strings.isArabic) "فاتح" else "Light",
                            icon = Icons.Rounded.LightMode,
                            selected = prefs.themeMode == ThemeMode.WARM_LIGHT,
                            onClick = { onChangeTheme(ThemeMode.WARM_LIGHT) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // RYSAL Touch & Eye Comfort Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().testTag("settings_touch_card")
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = rysal.accentStrong,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (strings.isArabic) "لمسة RYSAL وراحة العين" else "RYSAL Touch & Eye Comfort",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (strings.isArabic) "ألوان مريحة للعين، حركة هادئة، وتحكم كامل" else "Calm botanical tones, smooth motion & privacy",
                                style = MaterialTheme.typography.bodySmall,
                                color = rysal.bubbleMeta
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)

                    // Reduce motion switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = !prefs.reduceMotion
                                onToggleReduceMotion?.invoke(next) ?: scope.launch { app?.preferencesManager?.setReduceMotion(next) }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = if (strings.isArabic) "تقليل الحركة والانتقالات" else "Reduce Motion",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (strings.isArabic) "تعطيل أو تخفيف التأثيرات الحركية لراحة العين والبطارية" else "Disable or soften animated transitions",
                                style = MaterialTheme.typography.bodySmall,
                                color = rysal.bubbleMeta
                            )
                        }
                        Switch(
                            checked = prefs.reduceMotion,
                            onCheckedChange = { next ->
                                onToggleReduceMotion?.invoke(next) ?: scope.launch { app?.preferencesManager?.setReduceMotion(next) }
                            },
                            modifier = Modifier.testTag("toggle_reduce_motion")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp, end = 16.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)

                    // Chat sounds switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = !prefs.chatSoundsEnabled
                                onToggleChatSounds?.invoke(next) ?: scope.launch { app?.preferencesManager?.setChatSoundsEnabled(next) }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = if (strings.isArabic) "أصوات المحادثة اللطيفة" else "Gentle In-Chat Sounds",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (strings.isArabic) "نغمات هادئة عند إرسال واستقبال الرسائل داخل التطبيق" else "Subtle sound effects for sent and received messages",
                                style = MaterialTheme.typography.bodySmall,
                                color = rysal.bubbleMeta
                            )
                        }
                        Switch(
                            checked = prefs.chatSoundsEnabled,
                            onCheckedChange = { next ->
                                onToggleChatSounds?.invoke(next) ?: scope.launch { app?.preferencesManager?.setChatSoundsEnabled(next) }
                            },
                            modifier = Modifier.testTag("toggle_chat_sounds")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp, end = 16.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)

                    // Reaction effects switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = !prefs.reactionEffectsEnabled
                                onToggleReactionEffects?.invoke(next) ?: scope.launch { app?.preferencesManager?.setReactionEffectsEnabled(next) }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = if (strings.isArabic) "تأثيرات التفاعلات البصرية" else "Reaction Visual Feedback",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (strings.isArabic) "نبض بصري خفيف عند اختيار تفاعل الإيموجي" else "Gentle scale bounce when selecting emoji reactions",
                                style = MaterialTheme.typography.bodySmall,
                                color = rysal.bubbleMeta
                            )
                        }
                        Switch(
                            checked = prefs.reactionEffectsEnabled,
                            onCheckedChange = { next ->
                                onToggleReactionEffects?.invoke(next) ?: scope.launch { app?.preferencesManager?.setReactionEffectsEnabled(next) }
                            },
                            modifier = Modifier.testTag("toggle_reaction_effects")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp, end = 16.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)

                    // Typing indicator privacy switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = !prefs.showTypingIndicator
                                onToggleShowTypingIndicator?.invoke(next) ?: scope.launch { app?.preferencesManager?.setShowTypingIndicator(next) }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = if (strings.isArabic) "إظهار مؤشر الكتابة للآخرين" else "Send Typing Indicator",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (strings.isArabic) "مشاركة حالة 'يكتب الآن...' مع الطرف الآخر أثناء المراسلة" else "Share typing status while composing a message",
                                style = MaterialTheme.typography.bodySmall,
                                color = rysal.bubbleMeta
                            )
                        }
                        Switch(
                            checked = prefs.showTypingIndicator,
                            onCheckedChange = { next ->
                                onToggleShowTypingIndicator?.invoke(next) ?: scope.launch { app?.preferencesManager?.setShowTypingIndicator(next) }
                            },
                            modifier = Modifier.testTag("toggle_typing_indicator")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp, end = 16.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)

                    // Upcoming reminders row
                    GroupedSettingsRow(
                        icon = Icons.Rounded.Alarm,
                        iconTint = rysal.accentStrong,
                        title = if (strings.isArabic) "تذكيرات الرسائل المجدولة" else "Scheduled Message Reminders",
                        subtitle = if (strings.isArabic) "${allReminders.size} تذكير نشط" else "${allReminders.size} active reminders",
                        onClick = { showUpcomingReminders = true },
                        modifier = Modifier.testTag("settings_reminders_row")
                    )
                }
            }
        }

        // Grouped Settings Card (WhatsApp-style clean list)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    if (onOpenStarred != null) {
                        GroupedSettingsRow(
                            icon = Icons.Rounded.Star,
                            iconTint = StarMutedAccent,
                            title = strings.starredMessages,
                            subtitle = if (strings.isArabic) "$starredCount رسالة مميزة" else "$starredCount starred",
                            onClick = onOpenStarred,
                            modifier = Modifier.testTag("settings_starred_messages_row")
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 66.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                    }
                    GroupedSettingsRow(
                        icon = Icons.Rounded.Language,
                        iconTint = InfoBlue,
                        title = strings.languageTitle,
                        subtitle = if (prefs.language == "ar") "العربية (RTL)" else "English (LTR)",
                        onClick = { onChangeLanguage(if (prefs.language == "ar") "en" else "ar") }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 66.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                    GroupedSettingsRow(
                        icon = Icons.Rounded.Security,
                        iconTint = EmeraldOnline,
                        title = strings.privacySettings,
                        subtitle = if (strings.isArabic) "آخر ظهور، الصورة الشخصية، القصص" else "Last seen, photo, stories",
                        onClick = { showPrivacy = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 66.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                    GroupedSettingsRow(
                        icon = Icons.Rounded.Devices,
                        iconTint = VioletBadge,
                        title = strings.sessionsTitle,
                        subtitle = if (strings.isArabic) "${sessions.count { !it.revoked }} جهاز نشط" else "${sessions.count { !it.revoked }} active devices",
                        onClick = { showSessions = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 66.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                    GroupedSettingsRow(
                        icon = Icons.Rounded.Notifications,
                        iconTint = EmeraldOnline,
                        title = if (strings.isArabic) "تصنيفات الإشعارات" else "Notification Categories",
                        subtitle = if (strings.isArabic) "التفاعلات، الردود، الصداقات، الحالات" else "Reactions, replies, friends, stories",
                        onClick = { showNotifCats = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 66.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                    GroupedSettingsRow(
                        icon = Icons.Rounded.DataSaverOn,
                        iconTint = InfoBlue,
                        title = if (strings.isArabic) "البيانات وجودة الوسائط" else "Data & Media Quality",
                        subtitle = if (prefs.compressImagesForDataSaver || prefs.lowDataMode)
                            (if (strings.isArabic) "وضع توفير البيانات مفعّل" else "Data saver enabled")
                        else (if (strings.isArabic) "جودة صور عالية + الردود السريعة" else "High quality images + quick replies"),
                        onClick = { showDataPrefs = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 66.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                    GroupedSettingsRow(
                        icon = Icons.Rounded.Backup,
                        iconTint = TealBadge,
                        title = if (strings.isArabic) "النسخ الاحتياطي المشفّر" else "Encrypted Backup",
                        subtitle = if (strings.isArabic) "AES-256-GCM بكلمة مرور خاصة بك" else "AES-256-GCM passphrase protected",
                        onClick = { showBackup = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 66.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                    GroupedSettingsRow(
                        icon = Icons.Rounded.Storage,
                        iconTint = VioletBadge,
                        title = if (strings.isArabic) "إدارة المساحة على الجهاز" else "Storage Manager",
                        subtitle = if (strings.isArabic) "فحص وحذف الملفات الصوتية والمؤقتة" else "Inspect & clean local cache",
                        onClick = { showStorage = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 66.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                    GroupedSettingsRow(
                        icon = Icons.Rounded.SystemUpdate,
                        iconTint = TealBadge,
                        title = strings.updatesCenter,
                        subtitle = if (hasUpdate) "تحديث متاح: ${latestRelease.versionName}" else "الإصدار الحالي v$currentVersionCode",
                        onClick = { showUpdates = true }
                    )
                }
            }
        }

        // Transparency & Security Badge Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.Shield, null, tint = EmeraldOnline, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (strings.isArabic) "مجاني 100% — بدون إعلانات أو اشتراكات" else "100% Free — No Ads or Subscriptions",
                            color = EmeraldOnline,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (strings.isArabic) "الاتصال مؤمّن بـ TLS والصلاحيات محمية على الخادم. التشفير من طرف إلى طرف (E2EE) غير مُفعّل في هذه النسخة."
                            else "Security notice: TLS + server-side RBAC are active. Full E2EE protocol is not yet enabled in this release.",
                            style = MaterialTheme.typography.labelSmall,
                            color = rysal.bubbleMeta
                        )
                    }
                }
            }
        }

        // Sign Out Action
        item {
            Button(
                onClick = onSignOut,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CrimsonDanger.copy(alpha = 0.14f),
                    contentColor = CrimsonDanger
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.signOut, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showEditProfile) {
        var name by remember { mutableStateOf(me.displayName) }
        var bio by remember { mutableStateOf(me.bio) }
        var avatar by remember { mutableStateOf<String?>(null) }
        var avatarError by remember { mutableStateOf<String?>(null) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                val compressed = MediaHelper.compressAvatarToBase64(context, uri)
                if (compressed != null) {
                    avatar = compressed
                    avatarError = null
                } else {
                    avatarError = if (strings.isArabic) "تعذر ضغط الصورة المختارة — جرّب صورة أخرى" else "Could not compress selected image"
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (strings.isArabic) "تعديل الملف الشخصي" else "Edit Profile", color = rysal.accentStrong, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text("الاسم الظاهر") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bio, onValueChange = { bio = it.take(200) }, label = { Text("النبذة التعريفية") }, maxLines = 3, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    if (canEditUsername) {
                        OutlinedButton(
                            onClick = { showChangeUsername = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_profile_change_username_button")
                        ) {
                            Icon(Icons.Rounded.AlternateEmail, contentDescription = null, modifier = Modifier.size(18.dp), tint = rysal.accentStrong)
                            Spacer(Modifier.width(6.dp))
                            Text("${strings.editUsername} (@${me.username})", color = rysal.accentStrong)
                        }
                    }
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (avatar != null) "تم اختيار صورة جديدة ✓" else "تغيير الصورة الشخصية", color = rysal.accentStrong)
                    }
                    if (!avatarError.isNullOrBlank()) {
                        Text(avatarError.orEmpty(), color = CrimsonDanger, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.trim().isNotBlank(),
                    onClick = {
                        onUpdateProfile(name.trim(), bio.trim(), avatar)
                        showEditProfile = false
                    }
                ) { Text(strings.save, color = if (name.trim().isNotBlank()) rysal.accentStrong else rysal.bubbleMeta, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showEditProfile = false }) { Text(strings.cancel) } }
        )
    }

    if (showChangeUsername && canEditUsername) {
        val submitFn = onChangeUsername!!
        ChangeUsernameDialog(
            currentUsername = me.username,
            onDismiss = { showChangeUsername = false },
            onSubmit = submitFn
        )
    }

    if (showPrivacy) {
        var lastSeen by remember { mutableStateOf(enumValues<PrivacyLevel>().firstOrNull { it.name == me.privacyLastSeen } ?: PrivacyLevel.FRIENDS) }
        val lastSeenAllow = remember { mutableStateListOf(*me.privacyLastSeenAllowUids.toTypedArray()) }
        var photo by remember { mutableStateOf(enumValues<PrivacyLevel>().firstOrNull { it.name == me.privacyPhoto } ?: PrivacyLevel.EVERYONE) }
        var stories by remember { mutableStateOf(enumValues<PrivacyLevel>().firstOrNull { it.name == me.privacyStories } ?: PrivacyLevel.FRIENDS) }
        val storiesAllow = remember { mutableStateListOf(*me.privacyStoriesAllowUids.toTypedArray()) }
        var privMessages by remember { mutableStateOf(enumValues<PrivacyLevel>().firstOrNull { it.name == me.privacyMessages } ?: PrivacyLevel.EVERYONE) }
        var privGroups by remember { mutableStateOf(enumValues<PrivacyLevel>().firstOrNull { it.name == me.privacyGroups } ?: PrivacyLevel.FRIENDS) }
        var showEditHistory by remember { mutableStateOf(me.showEditHistory) }
        val privacyLabel: (PrivacyLevel) -> String = { lvl ->
            when (lvl) {
                PrivacyLevel.EVERYONE -> if (strings.isArabic) "الجميع" else "Everyone"
                PrivacyLevel.FRIENDS -> if (strings.isArabic) "الأصدقاء" else "Contacts"
                PrivacyLevel.SPECIFIC -> if (strings.isArabic) "محدّدون" else "Specific"
                PrivacyLevel.NOBODY -> if (strings.isArabic) "لا أحد" else "Nobody"
            }
        }
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.privacySettings, color = rysal.accentStrong, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                if (strings.isArabic) "آخر ظهور ومتصل الآن" else "Last seen and online",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(PrivacyLevel.entries) { lvl ->
                                    FilterPillChip(label = privacyLabel(lvl), selected = lastSeen == lvl, onClick = { lastSeen = lvl })
                                }
                            }
                            if (lastSeen == PrivacyLevel.SPECIFIC && contacts.isNotEmpty()) {
                                Text(if (strings.isArabic) "المسموح لهم برؤية حالتك:" else "Allowed contacts:", style = MaterialTheme.typography.labelSmall)
                                contacts.take(12).forEach { c ->
                                    val checked = c.friendUid in lastSeenAllow
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                                        if (checked) lastSeenAllow.remove(c.friendUid) else lastSeenAllow.add(c.friendUid)
                                    }) {
                                        Checkbox(checked = checked, onCheckedChange = {
                                            if (it) lastSeenAllow.add(c.friendUid) else lastSeenAllow.remove(c.friendUid)
                                        })
                                        Text("${c.friendDisplayName} (@${c.friendUsername})", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (strings.isArabic) "الصورة الشخصية" else "Profile photo", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf(PrivacyLevel.EVERYONE, PrivacyLevel.FRIENDS, PrivacyLevel.NOBODY)) { lvl ->
                                    FilterPillChip(label = privacyLabel(lvl), selected = photo == lvl, onClick = { photo = lvl })
                                }
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (strings.isArabic) "القصص والحالات" else "Status updates", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(PrivacyLevel.entries) { lvl ->
                                    FilterPillChip(label = privacyLabel(lvl), selected = stories == lvl, onClick = { stories = lvl })
                                }
                            }
                            if (stories == PrivacyLevel.SPECIFIC && contacts.isNotEmpty()) {
                                Text(if (strings.isArabic) "المسموح لهم برؤية قصصك:" else "Allowed story viewers:", style = MaterialTheme.typography.labelSmall)
                                contacts.take(12).forEach { c ->
                                    val checked = c.friendUid in storiesAllow
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                                        if (checked) storiesAllow.remove(c.friendUid) else storiesAllow.add(c.friendUid)
                                    }) {
                                        Checkbox(checked = checked, onCheckedChange = {
                                            if (it) storiesAllow.add(c.friendUid) else storiesAllow.remove(c.friendUid)
                                        })
                                        Text("${c.friendDisplayName} (@${c.friendUsername})", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (strings.isArabic) "من يمكنه مراسلتي" else "Who can message me", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf(PrivacyLevel.EVERYONE, PrivacyLevel.FRIENDS, PrivacyLevel.NOBODY)) { lvl ->
                                    FilterPillChip(label = privacyLabel(lvl), selected = privMessages == lvl, onClick = { privMessages = lvl })
                                }
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(if (strings.isArabic) "من يمكنه إضافتي للمجموعات" else "Who can add me to groups", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf(PrivacyLevel.EVERYONE, PrivacyLevel.FRIENDS, PrivacyLevel.NOBODY)) { lvl ->
                                    FilterPillChip(label = privacyLabel(lvl), selected = privGroups == lvl, onClick = { privGroups = lvl })
                                }
                            }
                        }
                    }
                    item {
                        SettingsSwitchRow(
                            label = if (strings.isArabic) "إظهار سجل تعديل الرسائل" else "Show message edit history",
                            checked = showEditHistory,
                            onCheckedChange = { showEditHistory = it }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val adv = onUpdateAdvancedPrivacy
                    if (adv != null) {
                        adv(lastSeen, lastSeenAllow.toList(), photo, emptyList(), stories, storiesAllow.toList(), privMessages, privGroups, showEditHistory)
                    } else {
                        onUpdatePrivacy(lastSeen, photo, stories)
                    }
                    showPrivacy = false
                }) {
                    Text(strings.save, color = rysal.accentStrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { showPrivacy = false }) { Text(strings.cancel) } }
        )
    }

    if (showSessions) {
        AlertDialog(
            onDismissRequest = { showSessions = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.sessionsTitle, color = rysal.accentStrong, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sessions.forEach { s ->
                        val isCurrent = s.id == prefs.sessionId
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${s.deviceName}${if (isCurrent) (if (strings.isArabic) " (هذا الجهاز)" else " (This device)") else ""}",
                                    color = if (s.revoked) rysal.bubbleMeta else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "${if (s.revoked) (if (strings.isArabic) "ملغاة" else "Revoked") else (if (strings.isArabic) "نشطة" else "Active")} • ${formatDateTimeFull(s.lastActiveAt?.toDate())}",
                                    color = if (s.revoked) rysal.bubbleMeta else EmeraldOnline,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (!s.revoked && !isCurrent && onRevokeSingleSession != null) {
                                TextButton(onClick = { onRevokeSingleSession(s.id) }) {
                                    Text(if (strings.isArabic) "خروج" else "Logout", color = CrimsonDanger)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    RysalGoldButton(text = strings.signOutOthers, onClick = { onRevokeOtherSessions(); showSessions = false }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { TextButton(onClick = { showSessions = false }) { Text(strings.close) } }
        )
    }

    if (showNotifCats) {
        AlertDialog(
            onDismissRequest = { showNotifCats = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (strings.isArabic) "تصنيفات الإشعارات" else "Notification Categories", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSwitchRow(if (strings.isArabic) "الرسائل المباشرة والمجموعات" else "Messages", prefs.notificationsEnabled) {
                        onToggleNotificationCategory?.invoke("messages", it)
                    }
                    SettingsSwitchRow(if (strings.isArabic) "الردود والاقتباسات" else "Replies", prefs.replyNotificationsEnabled) {
                        onToggleNotificationCategory?.invoke("replies", it)
                    }
                    SettingsSwitchRow(if (strings.isArabic) "التفاعلات (Reactions)" else "Reactions", prefs.reactionNotificationsEnabled) {
                        onToggleNotificationCategory?.invoke("reactions", it)
                    }
                    SettingsSwitchRow(if (strings.isArabic) "طلبات الصداقة" else "Friend Requests", prefs.friendNotificationsEnabled) {
                        onToggleNotificationCategory?.invoke("friends", it)
                    }
                    SettingsSwitchRow(if (strings.isArabic) "القصص والحالات الجديدة" else "Stories", prefs.storyNotificationsEnabled) {
                        onToggleNotificationCategory?.invoke("stories", it)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNotifCats = false }) { Text(strings.close) } }
        )
    }

    if (showDataPrefs) {
        AlertDialog(
            onDismissRequest = { showDataPrefs = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (strings.isArabic) "البيانات وجودة الوسائط" else "Data & Media Quality", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsSwitchRow(
                        if (strings.isArabic) "ضغط الصور لتوفير البيانات" else "Compress images (Data saver)",
                        prefs.compressImagesForDataSaver
                    ) { onToggleCompressImages?.invoke(it) }
                    SettingsSwitchRow(
                        if (strings.isArabic) "وضع الإنترنت الضعيف (Low-Data)" else "Low-data mode",
                        prefs.lowDataMode
                    ) { onToggleLowDataMode?.invoke(it) }
                    SettingsSwitchRow(
                        if (strings.isArabic) "إظهار شريط الردود السريعة" else "Show quick replies bar",
                        prefs.quickRepliesEnabled
                    ) { onToggleQuickReplies?.invoke(it) }
                    Text(
                        if (strings.isArabic) "ملاحظة: الصور المرسلة مباشرة داخل Firestore تخضع لحد الوثيقة (~1MB). لرفع صور أصلية متعددة الميجابايت يتطلب تفعيل Firebase Storage."
                        else "Note: Inline photos in Firestore are capped by the 1MB doc limit. Raw multi-MB originals require Firebase Storage.",
                        style = MaterialTheme.typography.labelSmall,
                        color = rysal.bubbleMeta
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showDataPrefs = false }) { Text(strings.close) } }
        )
    }

    if (showBackup) {
        var passphrase by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var pendingExportJson by remember { mutableStateOf<String?>(null) }

        val createDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val payload = pendingExportJson
            pendingExportJson = null
            if (uri != null && payload != null) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    onNotify?.invoke("تم حفظ النسخة الاحتياطية المشفرة بنجاح")
                }.onFailure {
                    onNotify?.invoke("تعذّر حفظ ملف النسخة الاحتياطية")
                }
            }
        }

        val openDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null && onImportEncryptedBackup != null) {
                scope.launch {
                    busy = true
                    val raw = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    }.getOrNull()
                    if (raw.isNullOrBlank()) {
                        onNotify?.invoke("تعذّر قراءة ملف النسخة الاحتياطية")
                    } else {
                        onImportEncryptedBackup(passphrase, raw)
                            .onSuccess { msg -> onNotify?.invoke(msg) }
                            .onFailure { onNotify?.invoke(it.localizedMessage ?: "كلمة المرور خاطئة أو الملف تالف") }
                    }
                    busy = false
                }
            }
        }

        AlertDialog(
            onDismissRequest = { if (!busy) showBackup = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (strings.isArabic) "النسخ الاحتياطي المشفّر (AES-256-GCM)" else "Encrypted Backup", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (strings.isArabic) "تُشفَّر المحادثات والمسودات المحلية بخوارزمية AES-256-GCM ومفتاح PBKDF2 قبل حفظها. تذكّر كلمة المرور جيدًا."
                        else "Local chats & drafts are encrypted with AES-256-GCM + PBKDF2 before export.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(if (strings.isArabic) "كلمة مرور التشفير (8 أحرف على الأقل)" else "Encryption passphrase (min 8 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = passphrase.length >= 8 && !busy && onExportEncryptedBackup != null,
                        onClick = {
                            val exp = onExportEncryptedBackup ?: return@Button
                            scope.launch {
                                busy = true
                                exp(passphrase).onSuccess { json ->
                                    pendingExportJson = json
                                    createDocLauncher.launch("rysal_backup_${System.currentTimeMillis()}.json")
                                }.onFailure {
                                    onNotify?.invoke(it.localizedMessage ?: "فشل إنشاء النسخة")
                                }
                                busy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (strings.isArabic) "تصدير نسخة مشفرة" else "Export Encrypted Backup")
                    }
                    OutlinedButton(
                        enabled = passphrase.length >= 8 && !busy && onImportEncryptedBackup != null,
                        onClick = { openDocLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (strings.isArabic) "استعادة من ملف نسخة مشفرة" else "Restore Encrypted Backup")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBackup = false }, enabled = !busy) { Text(strings.close) } }
        )
    }

    if (showStorage) {
        var report by remember { mutableStateOf<StorageReport>(StorageManager.scan(context)) }
        AlertDialog(
            onDismissRequest = { showStorage = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (strings.isArabic) "إدارة المساحة على الجهاز" else "Storage Manager", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (strings.isArabic) "الإجمالي المحلي: ${MediaHelper.formatFileSize(report.totalBytes)}"
                        else "Total local cache: ${MediaHelper.formatFileSize(report.totalBytes)}",
                        fontWeight = FontWeight.Bold,
                        color = rysal.accentStrong
                    )
                    Text(
                        text = (if (strings.isArabic) "• الرسائل الصوتية: " else "• Voice notes: ") + MediaHelper.formatFileSize(report.voiceBytes) +
                            "\n" + (if (strings.isArabic) "• قاعدة البيانات المحلية: " else "• Local DB: ") + MediaHelper.formatFileSize(report.databaseBytes) +
                            "\n" + (if (strings.isArabic) "• ذاكرة مؤقتة أخرى: " else "• Other cache: ") + MediaHelper.formatFileSize(report.otherCacheBytes),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (report.largeItems.isNotEmpty()) {
                        HorizontalDivider()
                        LazyColumn(modifier = Modifier.fillMaxWidth().height(150.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(report.largeItems.take(15), key = { it.path }) { item ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                                        Text("${item.category} • ${MediaHelper.formatFileSize(item.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = rysal.bubbleMeta)
                                    }
                                    IconButton(onClick = {
                                        StorageManager.deleteItems(context, listOf(item.path))
                                        report = StorageManager.scan(context)
                                    }) {
                                        Icon(Icons.Rounded.Delete, null, tint = CrimsonDanger, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val freed = StorageManager.clearVoiceCache(context)
                            report = StorageManager.scan(context)
                            onNotify?.invoke("تم تحرير ${MediaHelper.formatFileSize(freed)} من كاش الصوتيات")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (strings.isArabic) "تنظيف كاش الرسائل الصوتية" else "Clear voice cache", color = CrimsonDanger)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showStorage = false }) { Text(strings.close) } }
        )
    }

    if (showUpdates) {
        AlertDialog(
            onDismissRequest = { showUpdates = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.updatesCenter, color = rysal.accentStrong, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (latestRelease == null) {
                        Text(
                            if (strings.isArabic) "أنت تستخدم أحدث إصدار متاح (v${com.example.BuildConfig.VERSION_NAME} - build $currentVersionCode)."
                            else "You are on the latest available version (v${com.example.BuildConfig.VERSION_NAME} - build $currentVersionCode)."
                        )
                    } else {
                        Text("الإصدار: ${latestRelease.versionName} (${latestRelease.versionCode})", fontWeight = FontWeight.Bold, color = rysal.accentStrong)
                        Text(latestRelease.changelog)
                        Text("SHA-256: ${latestRelease.sha256}", style = MaterialTheme.typography.labelSmall, color = rysal.bubbleMeta)
                        Text(
                            if (strings.isArabic) "ملاحظة: يتطلب تثبيت APK تأكيد المستخدم وصلاحيات Android." else "Note: Installing APK requires explicit Android user confirmation.",
                            style = MaterialTheme.typography.labelSmall,
                            color = rysal.bubbleMeta
                        )
                        val parsedUri = runCatching { Uri.parse(latestRelease.downloadUrl.trim()) }.getOrNull()
                        val isSafeHttps = parsedUri != null &&
                            parsedUri.scheme.equals("https", ignoreCase = true) &&
                            !parsedUri.host.isNullOrBlank()
                        if (isSafeHttps && parsedUri != null) {
                            RysalGoldButton(
                                text = if (strings.isArabic) "فتح رابط التنزيل الآمن" else "Open secure download",
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, parsedUri))
                                    }.onFailure {
                                        onNotify?.invoke(
                                            if (strings.isArabic) "لا يوجد متصفح متاح لفتح الرابط"
                                            else "No browser available to open link"
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUpdates = false }) { Text(strings.close) } }
        )
    }

    if (showUpcomingReminders) {
        UpcomingRemindersDialog(
            reminders = allReminders,
            onDismiss = { showUpcomingReminders = false },
            onDelete = { id ->
                onCancelReminder?.invoke(id)
            }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ThemeModeTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rysal = LocalRysalColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) rysal.accentSoftBg else rysal.searchPillBg)
            .border(
                width = if (selected) 1.3.dp else 0.dp,
                color = if (selected) rysal.accent else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) rysal.accentStrong else rysal.bubbleMeta,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) rysal.accentStrong else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun GroupedSettingsRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rysal = LocalRysalColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = rysal.bubbleMeta)
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = rysal.bubbleMeta,
            modifier = Modifier.size(20.dp)
        )
    }
}
