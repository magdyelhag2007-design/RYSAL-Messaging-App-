package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.LocalAppStrings
import com.example.data.firebase.PeerDirectoryState
import com.example.data.model.ContactEntry
import com.example.data.model.ContactRelation
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.MessageType
import com.example.data.model.SystemConfig
import com.example.data.model.UserProfile
import com.example.ui.components.FilterPillChip
import com.example.ui.components.LuxuryAvatar
import com.example.ui.components.OriginalOwnerLabel
import com.example.ui.components.OwnerBadgeChip
import com.example.ui.components.RysalGoldButton
import com.example.ui.components.RysalSearchBar
import com.example.ui.components.UnreadBadgePill
import com.example.ui.components.VerifiedBlueTick
import com.example.ui.components.formatChatTimestamp
import com.example.ui.theme.LocalRysalColors

private enum class ChatFilter { ALL, GROUPS, PINNED, ARCHIVED }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatsListScreen(
    me: UserProfile,
    conversations: List<Conversation>,
    contacts: List<ContactEntry>,
    systemConfig: SystemConfig?,
    isVerifiedOwner: Boolean = false,
    onOpenConversation: (Conversation) -> Unit,
    onToggleFlag: (Conversation, String) -> Unit,
    onCreateGroup: (title: String, desc: String, members: List<ContactEntry>) -> Unit,
    onFlushQueue: () -> Unit,
    onGoToContacts: () -> Unit,
    onQuickToggleTheme: (() -> Unit)? = null,
    peerPresence: Map<String, com.example.data.firebase.PresencePacket> = emptyMap(),
    peerDir: PeerDirectoryState = PeerDirectoryState(),
    drafts: Map<String, String> = emptyMap(),
    pendingRequestsCount: Int = 0,
    newStoriesCount: Int = 0,
    missedCallsCount: Int = 0,
    chatMutedUntilMs: Map<String, Long> = emptyMap(),
    onOpenStarred: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(ChatFilter.ALL) }
    var showNewGroupDialog by remember { mutableStateOf(false) }

    val archivedCount = remember(conversations, me.uid) {
        conversations.count { me.uid in it.archivedBy }
    }
    val pinnedCount = remember(conversations, me.uid) {
        conversations.count { me.uid in it.pinnedBy && me.uid !in it.archivedBy }
    }
    val groupsCount = remember(conversations, me.uid) {
        conversations.count { it.conversationType == ConversationType.GROUP && me.uid !in it.archivedBy }
    }

    val displayed = remember(conversations, activeFilter, searchQuery, me.uid, peerDir) {
        val byFilter = conversations.filter { conv ->
            val archived = me.uid in conv.archivedBy
            when (activeFilter) {
                ChatFilter.ALL -> !archived
                ChatFilter.GROUPS -> !archived && conv.conversationType == ConversationType.GROUP
                ChatFilter.PINNED -> !archived && me.uid in conv.pinnedBy
                ChatFilter.ARCHIVED -> archived
            }
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) byFilter
        else byFilter.filter { conv ->
            val peerUid = conv.memberUids.firstOrNull { it != me.uid }
            peerDir.conversationTitle(conv, me.uid).contains(q, ignoreCase = true) ||
                peerDir.usernameFor(peerUid, conv.peerUsername(me.uid)).contains(q, ignoreCase = true) ||
                conv.lastMessageText.contains(q, ignoreCase = true)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Calm RYSAL Sage Top AppBar
            val appBarColor = rysal.headerBarBg
            val appBarContent = rysal.headerBarFg
            Surface(color = appBarColor, shadowElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "RYSAL",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.4.sp
                                ),
                                color = appBarContent
                            )
                            if (isVerifiedOwner) {
                                Spacer(Modifier.width(8.dp))
                                OwnerBadgeChip(strings.ownerBadge)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onOpenStarred != null) {
                                IconButton(
                                    onClick = onOpenStarred,
                                    modifier = Modifier.testTag("open_starred_messages_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.StarOutline,
                                        contentDescription = strings.starredMessages,
                                        tint = appBarContent
                                    )
                                }
                            }
                            if (onQuickToggleTheme != null) {
                                IconButton(
                                    onClick = onQuickToggleTheme,
                                    modifier = Modifier.testTag("quick_theme_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = if (rysal.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        contentDescription = strings.themeTitle,
                                        tint = appBarContent
                                    )
                                }
                            }
                            IconButton(
                                onClick = onGoToContacts,
                                modifier = Modifier.testTag("header_add_friend_button")
                            ) {
                                Icon(
                                    Icons.Rounded.PersonAdd,
                                    contentDescription = strings.tabContacts,
                                    tint = appBarContent
                                )
                            }
                            IconButton(
                                onClick = onFlushQueue,
                                modifier = Modifier.testTag("sync_queue_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Sync,
                                    contentDescription = "Sync",
                                    tint = appBarContent
                                )
                            }
                        }
                    }
                }
            }

            Surface(color = MaterialTheme.colorScheme.background) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(10.dp))
                    // Search Pill
                    RysalSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = if (strings.isArabic) "ابحث في محادثاتك..." else "Search chats...",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    // Filter Chips Row (WhatsApp-style)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterPillChip(
                            label = if (strings.isArabic) "الكل" else "All",
                            selected = activeFilter == ChatFilter.ALL,
                            onClick = { activeFilter = ChatFilter.ALL }
                        )
                        FilterPillChip(
                            label = if (strings.isArabic) "المجموعات" else "Groups",
                            selected = activeFilter == ChatFilter.GROUPS,
                            count = groupsCount,
                            onClick = { activeFilter = ChatFilter.GROUPS }
                        )
                        FilterPillChip(
                            label = if (strings.isArabic) "المثبتة" else "Pinned",
                            selected = activeFilter == ChatFilter.PINNED,
                            count = pinnedCount,
                            onClick = { activeFilter = ChatFilter.PINNED }
                        )
                        if (archivedCount > 0 || activeFilter == ChatFilter.ARCHIVED) {
                            FilterPillChip(
                                label = strings.archivedChats,
                                selected = activeFilter == ChatFilter.ARCHIVED,
                                count = archivedCount,
                                onClick = {
                                    activeFilter = if (activeFilter == ChatFilter.ARCHIVED) ChatFilter.ALL else ChatFilter.ARCHIVED
                                },
                                modifier = Modifier.testTag("toggle_archived_button")
                            )
                        }
                    }
                    HorizontalDivider(thickness = 0.6.dp, color = rysal.dividerSubtle)
                }
            }

            // Announcement Banner (if Owner published one)
            AnimatedVisibility(
                visible = !systemConfig?.announcement.isNullOrBlank(),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(rysal.accentSoftBg)
                        .border(0.8.dp, rysal.accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Campaign, null, tint = rysal.accentStrong, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = systemConfig?.announcement.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // Missed Notifications Summary Card (Friends / Stories / Missed Calls)
            val totalMissed = pendingRequestsCount + newStoriesCount + missedCallsCount
            if (totalMissed > 0 && activeFilter == ChatFilter.ALL && searchQuery.isBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .border(0.7.dp, rysal.accent.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                        .testTag("missed_summary_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, null, tint = rysal.accentStrong, modifier = Modifier.size(18.dp))
                        val parts = buildList {
                            if (pendingRequestsCount > 0) add(if (strings.isArabic) "$pendingRequestsCount طلب صداقة" else "$pendingRequestsCount requests")
                            if (missedCallsCount > 0) add(if (strings.isArabic) "$missedCallsCount مكالمة فائتة" else "$missedCallsCount missed calls")
                            if (newStoriesCount > 0) add(if (strings.isArabic) "$newStoriesCount حالة جديدة" else "$newStoriesCount new stories")
                        }
                        Text(
                            text = parts.joinToString(" • "),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (displayed.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(rysal.accentSoftBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (activeFilter) {
                                ChatFilter.ARCHIVED -> Icons.Rounded.Archive
                                ChatFilter.GROUPS -> Icons.Rounded.Group
                                else -> Icons.Rounded.ChatBubbleOutline
                            },
                            contentDescription = null,
                            tint = rysal.accentStrong,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = when {
                            searchQuery.isNotBlank() -> if (strings.isArabic) "لا توجد نتائج مطابقة" else "No matching chats"
                            activeFilter == ChatFilter.ARCHIVED -> strings.archivedChats
                            activeFilter == ChatFilter.GROUPS -> if (strings.isArabic) "لا توجد مجموعات بعد" else "No groups yet"
                            activeFilter == ChatFilter.PINNED -> if (strings.isArabic) "لا توجد محادثات مثبتة" else "No pinned chats"
                            else -> strings.emptyChatsTitle
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (activeFilter == ChatFilter.ALL && searchQuery.isBlank()) strings.emptyChatsDesc
                        else if (strings.isArabic) "جرّب تغيير الفلتر أو البحث بكلمة أخرى."
                        else "Try another filter or search term.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (activeFilter == ChatFilter.ALL && searchQuery.isBlank()) {
                        Spacer(Modifier.height(22.dp))
                        RysalGoldButton(
                            text = strings.searchByUsernameOnly,
                            onClick = onGoToContacts,
                            modifier = Modifier
                                .fillMaxWidth(0.78f)
                                .testTag("empty_go_contacts_button")
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    // Quick Archived Row on top of ALL (WhatsApp signature pattern)
                    if (activeFilter == ChatFilter.ALL && archivedCount > 0 && searchQuery.isBlank()) {
                        item(key = "archived_banner_row") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { activeFilter = ChatFilter.ARCHIVED }
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Archive,
                                        contentDescription = strings.archivedChats,
                                        tint = rysal.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(18.dp))
                                Text(
                                    text = strings.archivedChats,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$archivedCount",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = rysal.accentStrong
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 78.dp),
                                thickness = 0.5.dp,
                                color = rysal.dividerSubtle
                            )
                        }
                    }

                    items(displayed, key = { it.id }) { conv ->
                        val pinned = me.uid in conv.pinnedBy
                        val muteUntil = chatMutedUntilMs[conv.id] ?: 0L
                        val muted = me.uid in conv.mutedBy || muteUntil == Long.MAX_VALUE || muteUntil > System.currentTimeMillis()
                        val archived = me.uid in conv.archivedBy
                        val draftText = drafts[conv.id].orEmpty()
                        val unreadCount = conv.unreadCountFor(me.uid)
                        val isTyping = conv.isPeerTypingActive(me.uid)
                        var menuOpen by remember { mutableStateOf(false) }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = { onOpenConversation(conv) },
                                        onLongClick = { menuOpen = true }
                                    )
                                    .background(
                                        if (pinned) rysal.accentSoftBg.copy(alpha = if (rysal.isDark) 0.25f else 0.35f)
                                        else Color.Transparent
                                    )
                                    .testTag("conversation_card_${conv.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val peerUid = remember(conv.memberUids, me.uid) {
                                        if (conv.conversationType == ConversationType.DIRECT) {
                                            conv.memberUids.firstOrNull { it != me.uid }
                                        } else null
                                    }
                                    val peerUsername = remember(conv.participantUsernames, peerDir.usernameByUid, me.uid, peerUid) {
                                        if (conv.conversationType == ConversationType.DIRECT) {
                                            peerDir.usernameFor(peerUid, conv.peerUsername(me.uid))
                                        } else ""
                                    }
                                    val isPeerOwner = peerUid != null && peerDir.isOriginalOwner(peerUid, peerUsername)
                                    val isPeerVer = peerUid != null && peerDir.isVerified(peerUid, peerUsername)
                                    val isPeerOnline = peerUid != null && (peerPresence[peerUid]?.isActivelyOnline() == true)
                                    val convDisplayTitle = peerDir.conversationTitle(conv, me.uid)
                                    LuxuryAvatar(
                                        name = convDisplayTitle,
                                        size = 54.dp,
                                        online = isPeerOnline,
                                        isOwnerBadge = isPeerOwner,
                                        avatarBase64 = if (conv.conversationType == ConversationType.DIRECT) peerDir.avatarFor(peerUid, peerUsername) else null
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (conv.conversationType == ConversationType.GROUP) {
                                                    Icon(
                                                        Icons.Rounded.Group,
                                                        contentDescription = null,
                                                        tint = rysal.accent,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                Text(
                                                    text = convDisplayTitle,
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 16.sp
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (isPeerVer) {
                                                    VerifiedBlueTick(size = 15.dp)
                                                }
                                                if (isPeerOwner) {
                                                    OriginalOwnerLabel(label = if (strings.isArabic) "المالك الأصلي" else "Owner")
                                                }
                                            }
                                            Text(
                                                text = formatChatTimestamp(conv.lastMessageAt?.toDate(), strings.isArabic),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (unreadCount > 0L) FontWeight.Bold else FontWeight.Normal
                                                ),
                                                color = when {
                                                    unreadCount > 0L -> if (rysal.isDark) Color(0xFF25D366) else Color(0xFF00A884)
                                                    isTyping || pinned -> rysal.accentStrong
                                                    else -> rysal.bubbleMeta
                                                }
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (!isTyping) {
                                                val previewIcon = when (conv.lastMessageType) {
                                                    MessageType.VOICE.name -> Icons.Rounded.Mic
                                                    MessageType.IMAGE.name -> Icons.Rounded.Image
                                                    MessageType.VIDEO.name -> Icons.Rounded.Videocam
                                                    MessageType.FILE.name -> Icons.Rounded.Description
                                                    else -> null
                                                }
                                                if (previewIcon != null) {
                                                    Icon(
                                                        previewIcon,
                                                        contentDescription = null,
                                                        tint = rysal.accent.copy(alpha = 0.85f),
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(Modifier.width(5.dp))
                                                }
                                            }
                                            Text(
                                                text = when {
                                                    isTyping -> strings.typingNow
                                                    draftText.isNotBlank() -> if (strings.isArabic) "مسودة: $draftText" else "Draft: $draftText"
                                                    conv.lastMessageText.isNotBlank() -> conv.lastMessageText
                                                    conv.lastMessageType == MessageType.VOICE.name ->
                                                        if (strings.isArabic) "رسالة صوتية" else "Voice message"
                                                    conv.lastMessageType == MessageType.IMAGE.name ->
                                                        if (strings.isArabic) "صورة" else "Photo"
                                                    conv.lastMessageType == MessageType.VIDEO.name ->
                                                        if (strings.isArabic) "فيديو" else "Video"
                                                    conv.lastMessageType == MessageType.FILE.name ->
                                                        if (strings.isArabic) "ملف" else "Document"
                                                    else -> if (strings.isArabic) "بدء المحادثة..." else "Start chatting..."
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = when {
                                                    isTyping -> rysal.accentStrong
                                                    draftText.isNotBlank() -> Color(0xFF008069)
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                fontWeight = if (isTyping || draftText.isNotBlank()) FontWeight.Medium else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (muted) {
                                                Spacer(Modifier.width(6.dp))
                                                Icon(
                                                    Icons.Rounded.NotificationsOff,
                                                    contentDescription = null,
                                                    tint = rysal.bubbleMeta,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            if (pinned) {
                                                Spacer(Modifier.width(6.dp))
                                                Icon(
                                                    Icons.Rounded.PushPin,
                                                    contentDescription = null,
                                                    tint = rysal.accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            if (unreadCount > 0L) {
                                                Spacer(Modifier.width(8.dp))
                                                UnreadBadgePill(
                                                    count = unreadCount,
                                                    modifier = Modifier.testTag("unread_badge_${conv.id}")
                                                )
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 82.dp),
                                    thickness = 0.5.dp,
                                    color = rysal.dividerSubtle
                                )
                            }

                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.PushPin, null, tint = rysal.accent) },
                                    text = { Text(if (pinned) (if (strings.isArabic) "إلغاء التثبيت" else "Unpin") else (if (strings.isArabic) "تثبيت المحادثة" else "Pin chat")) },
                                    onClick = { menuOpen = false; onToggleFlag(conv, "pinnedBy") }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            if (muted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                            null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    text = { Text(if (muted) (if (strings.isArabic) "إلغاء الكتم" else "Unmute") else (if (strings.isArabic) "كتم الإشعارات" else "Mute")) },
                                    onClick = { menuOpen = false; onToggleFlag(conv, "mutedBy") }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            if (archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                            null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    text = { Text(if (archived) (if (strings.isArabic) "إخراج من الأرشيف" else "Unarchive") else (if (strings.isArabic) "أرشفة" else "Archive")) },
                                    onClick = { menuOpen = false; onToggleFlag(conv, "archivedBy") }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Authentic WhatsApp Green Rounded-Square FAB
        FloatingActionButton(
            onClick = { showNewGroupDialog = true },
            shape = RoundedCornerShape(16.dp),
            containerColor = rysal.accent,
            contentColor = Color.White,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .size(58.dp)
                .testTag("new_group_fab")
        ) {
            Icon(Icons.Rounded.GroupAdd, contentDescription = strings.newGroup, tint = Color.White, modifier = Modifier.size(26.dp))
        }
    }

    if (showNewGroupDialog) {
        val friends = contacts.filter { it.relationEnum == ContactRelation.FRIEND }
        var groupTitle by remember { mutableStateOf("") }
        var groupDesc by remember { mutableStateOf("") }
        val selected = remember { mutableStateListOf<ContactEntry>() }

        AlertDialog(
            onDismissRequest = { showNewGroupDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GroupAdd, null, tint = rysal.accentStrong)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.newGroup, color = rysal.accentStrong, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = groupTitle,
                        onValueChange = { groupTitle = it.take(80) },
                        label = { Text(if (strings.isArabic) "اسم المجموعة" else "Group Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("group_title_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = groupDesc,
                        onValueChange = { groupDesc = it.take(200) },
                        label = { Text(if (strings.isArabic) "وصف المجموعة (اختياري)" else "Description (optional)") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (strings.isArabic) "الأعضاء (${selected.size}):" else "Members (${selected.size}):",
                        style = MaterialTheme.typography.labelLarge,
                        color = rysal.accentStrong
                    )
                    Spacer(Modifier.height(6.dp))
                    if (friends.isEmpty()) {
                        Text(
                            text = if (strings.isArabic) "أضف أصدقاء أولًا بالبحث باليوزر نيم." else "Add friends via @username first.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            friends.forEach { friend ->
                                val isSel = selected.any { it.friendUid == friend.friendUid }
                                val freshName = peerDir.displayNameFor(friend.friendUid, friend.friendDisplayName)
                                val freshUser = peerDir.usernameFor(friend.friendUid, friend.friendUsername)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (isSel) selected.removeAll { it.friendUid == friend.friendUid }
                                            else if (selected.none { it.friendUid == friend.friendUid }) selected.add(friend)
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isSel,
                                        onCheckedChange = { checked ->
                                            if (checked && selected.none { it.friendUid == friend.friendUid }) selected.add(friend)
                                            else if (!checked) selected.removeAll { it.friendUid == friend.friendUid }
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = rysal.accent, checkmarkColor = Color.White)
                                    )
                                    LuxuryAvatar(
                                        name = freshName,
                                        size = 34.dp,
                                        isOwnerBadge = peerDir.isOriginalOwner(friend.friendUid, freshUser),
                                        avatarBase64 = peerDir.avatarFor(friend.friendUid, freshUser)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(freshName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text("@$freshUser", style = MaterialTheme.typography.labelSmall, color = rysal.bubbleMeta)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = groupTitle.isNotBlank(),
                    onClick = {
                        showNewGroupDialog = false
                        onCreateGroup(groupTitle, groupDesc, selected.toList())
                    },
                    modifier = Modifier.testTag("confirm_create_group_button")
                ) {
                    Text(strings.save, color = rysal.accentStrong, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewGroupDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}
