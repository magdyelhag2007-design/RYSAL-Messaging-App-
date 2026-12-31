package com.example.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.LocalAppStrings
import com.example.data.firebase.PeerDirectoryState
import com.example.data.media.MediaHelper
import com.example.data.model.CallLog
import com.example.data.model.CallLogStatus
import com.example.data.model.ContactEntry
import com.example.data.model.ContactRelation
import com.example.data.model.Story
import com.example.data.model.UserProfile
import com.example.ui.components.LuxuryAvatar
import com.example.ui.components.OriginalOwnerLabel
import com.example.ui.components.VerifiedBlueTick
import com.example.ui.components.formatChatTimestamp
import com.example.ui.components.formatDateTimeFull
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldMuted
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalRysalColors

@Composable
fun StoriesScreen(
    me: UserProfile,
    stories: List<Story>,
    contacts: List<ContactEntry>,
    onPostStory: (caption: String, mediaInline: String?, bgHex: String, hiddenUids: List<String>) -> Unit,
    onViewStory: (Story) -> Unit,
    onArchiveStory: (String, Boolean) -> Unit,
    onDeleteStory: (String) -> Unit,
    peerDir: PeerDirectoryState = PeerDirectoryState()
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    val context = LocalContext.current
    var showCreate by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Story?>(null) }

    val myStories = remember(stories, me.uid) { stories.filter { it.authorUid == me.uid } }
    val friendStories = remember(stories, me.uid) { stories.filter { it.authorUid != me.uid } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            item {
                val barBg = if (rysal.isDark) Color(0xFF1F2C34) else Color(0xFF008069)
                Surface(color = barBg, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                        Text(
                            text = strings.tabStories,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White
                        )
                        Text(
                            text = if (strings.isArabic) "تختفي الحالات تلقائيًا بعد 24 ساعة مع تحكم كامل بالمشاهدين"
                            else "Updates disappear after 24h with full viewer control",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (rysal.isDark) Color(0xFF9FB2B9) else Color(0xFFE0F2EE)
                        )
                    }
                }
            }

            if (friendStories.isNotEmpty()) {
                item(key = "story_strip") {
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(friendStories.take(12), key = { "strip_${it.id}" }) { st ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(68.dp)
                                    .clickable { viewing = st; onViewStory(st) }
                            ) {
                                LuxuryAvatar(
                                    name = st.authorDisplayName,
                                    size = 58.dp,
                                    hasStoryRing = true,
                                    storyViewed = me.uid in st.viewerUids,
                                    isOwnerBadge = peerDir.isOriginalOwner(st.authorUid, st.authorUsername),
                                    avatarBase64 = peerDir.avatarFor(st.authorUid, st.authorUsername)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = st.authorDisplayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = rysal.dividerSubtle)
                }
            }

            // WhatsApp-style "My Status" hero row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showCreate = true }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(58.dp)) {
                        LuxuryAvatar(
                            name = me.displayName,
                            size = 56.dp,
                            hasStoryRing = myStories.isNotEmpty(),
                            avatarBase64 = me.avatarInline
                        )
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(GoldPrimary)
                                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (strings.isArabic) "حالتي" else "My Status",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (myStories.isEmpty()) {
                                if (strings.isArabic) "اضغط لنشر قصة جديدة لمدة 24 ساعة" else "Tap to add a 24h status update"
                            } else {
                                if (strings.isArabic) "لديك ${myStories.size} قصة نشطة • اضغط للإضافة" else "${myStories.size} active • tap to add"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = rysal.bubbleMeta
                        )
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = rysal.dividerSubtle)
            }

            // My Active Stories Management
            if (myStories.isNotEmpty()) {
                item {
                    Text(
                        text = if (strings.isArabic) "قصصي المنشورة" else "My active updates",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = rysal.accentStrong,
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 6.dp)
                    )
                }
                items(myStories, key = { "mine_${it.id}" }) { story ->
                    StoryRowItem(
                        story = story,
                        isMine = true,
                        viewed = false,
                        peerDir = peerDir,
                        onClick = { viewing = story; onViewStory(story) },
                        onArchive = { onArchiveStory(story.id, !story.archived) },
                        onDelete = { onDeleteStory(story.id) }
                    )
                }
            }

            // Friends Recent Updates
            item {
                Text(
                    text = if (strings.isArabic) "التحديثات الأخيرة" else "Recent updates",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = rysal.accentStrong,
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 6.dp)
                )
            }
            if (friendStories.isEmpty()) {
                item {
                    Text(
                        text = if (strings.isArabic) "لا توجد حالات من أصدقائك حاليًا." else "No recent updates from friends.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = rysal.bubbleMeta,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                    )
                }
            } else {
                items(friendStories, key = { it.id }) { story ->
                    StoryRowItem(
                        story = story,
                        isMine = false,
                        viewed = me.uid in story.viewerUids,
                        peerDir = peerDir,
                        onClick = { viewing = story; onViewStory(story) },
                        onArchive = {},
                        onDelete = {}
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            shape = RoundedCornerShape(16.dp),
            containerColor = rysal.accent,
            contentColor = Color.White,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .size(58.dp)
                .testTag("add_story_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = strings.addStory, tint = Color.White, modifier = Modifier.size(26.dp))
        }
    }

    if (showCreate) {
        var caption by remember { mutableStateOf("") }
        var imageB64 by remember { mutableStateOf<String?>(null) }
        val hiddenUids = remember { mutableStateListOf<String>() }
        val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) imageB64 = MediaHelper.compressImageToBase64(context, uri)
        }
        val friends = contacts.filter { it.relationEnum == ContactRelation.FRIEND }

        AlertDialog(
            onDismissRequest = { showCreate = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.addStory, color = rysal.accentStrong, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it.take(300) },
                        label = { Text(if (strings.isArabic) "نص القصة" else "Story caption") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Image, null, tint = rysal.accentStrong)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (imageB64 != null) "تم اختيار الصورة ✓" else (if (strings.isArabic) "إضافة صورة (اختياري)" else "Add photo (optional)"),
                            color = rysal.accentStrong
                        )
                    }
                    if (friends.isNotEmpty()) {
                        Text(if (strings.isArabic) "إخفاء القصة عن:" else "Hide from:", style = MaterialTheme.typography.labelLarge)
                        friends.take(8).forEach { fr ->
                            val isHidden = fr.friendUid in hiddenUids
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = isHidden, onCheckedChange = { c ->
                                    if (c) hiddenUids.add(fr.friendUid) else hiddenUids.remove(fr.friendUid)
                                })
                                Text("@${fr.friendUsername}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = caption.isNotBlank() || imageB64 != null,
                    onClick = {
                        onPostStory(caption, imageB64, "#0B2E26", hiddenUids.toList())
                        showCreate = false
                    }
                ) { Text(strings.send, color = rysal.accentStrong, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(strings.cancel) } }
        )
    }

    // Immersive Full-Screen Story Viewer Dialog
    viewing?.let { st ->
        val bmp = remember(st.mediaInlineData) { MediaHelper.decodeBase64Bitmap(st.mediaInlineData) }
        Dialog(
            onDismissRequest = { viewing = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0B141A), Color(0xFF0D2E25), Color(0xFF0B141A))
                        )
                    )
            ) {
                if (bmp != null) {
                    AsyncImage(
                        model = bmp,
                        contentDescription = "Story image",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xAA000000), Color.Transparent, Color(0xCC000000))
                                )
                            )
                    )
                }

                // Top Header inside Story Viewer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LuxuryAvatar(
                        name = st.authorDisplayName,
                        size = 40.dp,
                        hasStoryRing = true,
                        isOwnerBadge = peerDir.isOriginalOwner(st.authorUid, st.authorUsername),
                        avatarBase64 = if (st.authorUid == me.uid) me.avatarInline else peerDir.avatarFor(st.authorUid, st.authorUsername)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(st.authorDisplayName, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (peerDir.isVerified(st.authorUid, st.authorUsername)) VerifiedBlueTick(size = 15.dp)
                        }
                        Text(formatDateTimeFull(st.createdAt?.toDate()), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = { viewing = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White)
                    }
                }

                // Story Caption & View Count
                Column(
                    modifier = Modifier
                        .align(if (bmp != null) Alignment.BottomCenter else Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (st.caption.isNotBlank()) {
                        Text(
                            text = st.caption,
                            color = Color(0xFFE9EDEF),
                            style = if (bmp != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (st.authorUid == me.uid) {
                        Spacer(Modifier.height(16.dp))
                        Surface(
                            color = Color(0x66000000),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Visibility, null, tint = GoldBright, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("${st.viewerUids.size}", color = GoldBright, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryRowItem(
    story: Story,
    isMine: Boolean,
    viewed: Boolean,
    peerDir: PeerDirectoryState,
    onClick: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val rysal = LocalRysalColors.current
    val stIsOwner = peerDir.isOriginalOwner(story.authorUid, story.authorUsername)
    val stIsVer = peerDir.isVerified(story.authorUid, story.authorUsername)
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LuxuryAvatar(
                name = story.authorDisplayName,
                size = 54.dp,
                hasStoryRing = true,
                storyViewed = viewed,
                isOwnerBadge = stIsOwner,
                avatarBase64 = peerDir.avatarFor(story.authorUid, story.authorUsername)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        story.authorDisplayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (stIsVer) VerifiedBlueTick(size = 15.dp)
                    if (stIsOwner) OriginalOwnerLabel()
                }
                Text(
                    story.caption.ifBlank { if (story.mediaType == "IMAGE") "قصة بصورة" else "قصة" },
                    color = rysal.accent,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatChatTimestamp(story.createdAt?.toDate(), true) + (if (isMine && story.archived) " • مؤرشفة" else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = rysal.bubbleMeta
                )
            }
            if (isMine) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Visibility, null, tint = rysal.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("${story.viewerUids.size}", color = rysal.accentStrong, style = MaterialTheme.typography.labelMedium)
                    IconButton(onClick = onArchive) {
                        Icon(Icons.Rounded.Archive, contentDescription = "Archive", tint = rysal.bubbleMeta, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = CrimsonDanger, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(start = 84.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
    }
}

@Composable
fun CallsScreen(
    me: UserProfile,
    callLogs: List<CallLog>,
    friends: List<ContactEntry> = emptyList(),
    iceModeLabel: String = "STUN P2P",
    hasTurnRelay: Boolean = false,
    onCallFriend: ((peerUid: String, peerName: String, callType: com.example.data.model.CallType) -> Unit)? = null,
    peerDir: PeerDirectoryState = PeerDirectoryState()
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 84.dp)
    ) {
        item {
            val barBg = if (rysal.isDark) Color(0xFF1F2C34) else Color(0xFF008069)
            Surface(color = barBg, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.tabCalls,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (hasTurnRelay) EmeraldOnline.copy(alpha = 0.25f) else Color(0xFF005C4B)
                    ) {
                        Text(
                            text = iceModeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (hasTurnRelay) Color(0xFFD9FDD3) else Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .border(
                        0.8.dp,
                        (if (hasTurnRelay) EmeraldOnline else AmberWarning).copy(alpha = 0.45f),
                        RoundedCornerShape(18.dp)
                    ),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background((if (hasTurnRelay) EmeraldOnline else AmberWarning).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            null,
                            tint = if (hasTurnRelay) EmeraldOnline else AmberWarning,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            strings.callsNoticeTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (hasTurnRelay) EmeraldOnline else AmberWarning,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(strings.callsNoticeDesc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Quick-dial friends section
        val activeFriends = friends.filter { it.relationEnum == ContactRelation.FRIEND }
        if (activeFriends.isNotEmpty() && onCallFriend != null) {
            item {
                Text(
                    text = if (strings.isArabic) "اتصال سريع بأصدقائك" else "Quick call friends",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = rysal.accentStrong,
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 6.dp)
                )
            }
            items(activeFriends.take(10), key = { "qf_${it.friendUid}" }) { fr ->
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val qfIsOwner = peerDir.isOriginalOwner(fr.friendUid, fr.friendUsername)
                        val qfIsVer = peerDir.isVerified(fr.friendUid, fr.friendUsername)
                        LuxuryAvatar(
                            name = fr.friendDisplayName,
                            size = 46.dp,
                            isOwnerBadge = qfIsOwner,
                            avatarBase64 = peerDir.avatarFor(fr.friendUid, fr.friendUsername)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(fr.friendDisplayName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (qfIsVer) VerifiedBlueTick(size = 15.dp)
                            }
                            Text("@${fr.friendUsername}", style = MaterialTheme.typography.labelSmall, color = rysal.bubbleMeta)
                        }
                        IconButton(onClick = { onCallFriend(fr.friendUid, fr.friendDisplayName, com.example.data.model.CallType.AUDIO) }) {
                            Icon(Icons.Rounded.Call, contentDescription = "Audio Call", tint = rysal.accentStrong)
                        }
                        IconButton(onClick = { onCallFriend(fr.friendUid, fr.friendDisplayName, com.example.data.model.CallType.VIDEO) }) {
                            Icon(Icons.Rounded.Videocam, contentDescription = "Video Call", tint = rysal.accent)
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 74.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                }
            }
        }

        item {
            Text(
                text = if (strings.isArabic) "الأخيرة" else "Recent",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = rysal.accentStrong,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 6.dp)
            )
        }
        if (callLogs.isEmpty()) {
            item {
                Text(
                    if (strings.isArabic) "لا يوجد سجل مكالمات بعد." else "No call history yet.",
                    color = rysal.bubbleMeta,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                )
            }
        } else {
            items(callLogs, key = { it.id }) { log ->
                val outgoing = log.callerUid == me.uid
                val peerUid = if (outgoing) log.calleeUid else log.callerUid
                val peerName = if (outgoing) log.calleeName else log.callerName
                val callTypeEnum = if (log.callType == "VIDEO") com.example.data.model.CallType.VIDEO else com.example.data.model.CallType.AUDIO
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = onCallFriend != null) {
                                onCallFriend?.invoke(peerUid, peerName, callTypeEnum)
                            }
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isMissed = log.status == CallLogStatus.MISSED.name || log.status == CallLogStatus.CANCELLED.name
                        val logIsOwner = peerDir.isOriginalOwner(peerUid)
                        val logIsVer = peerDir.isVerified(peerUid)
                        LuxuryAvatar(
                            name = peerName,
                            size = 48.dp,
                            isOwnerBadge = logIsOwner,
                            avatarBase64 = peerDir.avatarFor(peerUid)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    peerName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isMissed && !outgoing) CrimsonDanger else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (logIsVer) VerifiedBlueTick(size = 15.dp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (outgoing) Icons.AutoMirrored.Rounded.CallMade else Icons.AutoMirrored.Rounded.CallReceived,
                                    contentDescription = null,
                                    tint = if (isMissed) CrimsonDanger else if (outgoing) EmeraldOnline else rysal.accent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "${if (isMissed) (if (outgoing) "لم يُردّ" else "فائتة") else if (outgoing) "صادرة" else "واردة"} • ${formatDateTimeFull(log.createdAt?.toDate())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isMissed) CrimsonDanger else rysal.bubbleMeta
                                )
                            }
                        }
                        IconButton(
                            onClick = { onCallFriend?.invoke(peerUid, peerName, callTypeEnum) },
                            enabled = onCallFriend != null
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(rysal.accentSoftBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (log.callType == "VIDEO") Icons.Rounded.Videocam else Icons.Rounded.Call,
                                    contentDescription = null,
                                    tint = rysal.accentStrong,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 76.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                }
            }
        }
    }
}
