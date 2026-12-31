package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.LocalAppStrings
import com.example.data.model.Conversation
import com.example.data.model.GroupAdminLog
import com.example.data.model.GroupJoinRequest
import com.example.data.model.GroupPoll
import com.example.data.model.GroupTopic
import com.example.data.model.GroupViolation
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.LocalRysalColors
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun GroupTopicsBar(
    topics: List<GroupTopic>,
    selectedTopicId: String?,
    isAdmin: Boolean,
    onSelectTopic: (String?) -> Unit,
    onAddTopic: () -> Unit,
    onDeleteTopic: (GroupTopic) -> Unit
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    if (topics.isEmpty() && !isAdmin) return

    Surface(color = rysal.headerBarBg.copy(alpha = 0.96f)) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "topic_all") {
                FilterChip(
                    selected = selectedTopicId == null,
                    onClick = { onSelectTopic(null) },
                    label = { Text(if (strings.isArabic) "الكل" else "All") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = rysal.accent,
                        selectedLabelColor = Color.White
                    )
                )
            }
            items(topics, key = { it.id }) { topic ->
                FilterChip(
                    selected = selectedTopicId == topic.id,
                    onClick = { onSelectTopic(topic.id) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Tag, null, modifier = Modifier.size(14.dp))
                    },
                    trailingIcon = if (isAdmin && selectedTopicId == topic.id) {
                        {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Delete topic",
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { onDeleteTopic(topic) }
                            )
                        }
                    } else null,
                    label = { Text(topic.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = rysal.accent,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White,
                        selectedTrailingIconColor = Color.White
                    )
                )
            }
            if (isAdmin) {
                item(key = "topic_add") {
                    FilterChip(
                        selected = false,
                        onClick = onAddTopic,
                        leadingIcon = { Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (strings.isArabic) "قسم" else "Topic") }
                    )
                }
            }
        }
    }
}

@Composable
fun CreateTopicDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                if (strings.isArabic) "إنشاء قسم فرعي" else "Create Topic",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(40) },
                label = { Text(if (strings.isArabic) "اسم القسم (مثل: إعلانات، نقاش)" else "Topic name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("topic_title_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title) },
                enabled = title.trim().isNotEmpty(),
                modifier = Modifier.testTag("create_topic_confirm")
            ) {
                Text(if (strings.isArabic) "إنشاء" else "Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun GroupAnnouncementBanner(
    text: String,
    isAdmin: Boolean,
    onEdit: () -> Unit
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    if (text.isBlank()) return
    Surface(
        color = rysal.accentSoftBg,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isAdmin) { onEdit() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Campaign, null, tint = rysal.accentStrong, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (strings.isArabic) "إعلان المجموعة المثبت" else "Pinned Announcement",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = rysal.accentStrong
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun GroupAnnouncementEditorDialog(
    currentText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var text by remember { mutableStateOf(currentText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                if (strings.isArabic) "الإعلان المثبت للمجموعة" else "Group Announcement",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(500) },
                label = { Text(if (strings.isArabic) "نص الإعلان (اتركه فارغًا للإزالة)" else "Announcement text") },
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onSave(text) }) {
                Text(if (strings.isArabic) "حفظ" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun GroupPollCard(
    poll: GroupPoll,
    myUid: String,
    canClose: Boolean,
    onVote: (Int) -> Unit,
    onClose: () -> Unit
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    val myVotes = remember(poll.votesByUid, myUid) {
        poll.votesByUid[myUid].orEmpty().map { it.toInt() }.toSet()
    }
    val hideResults = poll.hideResultsUntilClosed && !poll.closed
    val totalVoters = poll.votesByUid.size
    val totalMarks = remember(poll.votesByUid) {
        poll.votesByUid.values.sumOf { it.size }.coerceAtLeast(1)
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .border(0.8.dp, rysal.accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.HowToVote, null, tint = rysal.accentStrong, modifier = Modifier.size(18.dp))
                Text(
                    text = poll.question,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (poll.closed) {
                    Surface(color = rysal.bubbleMeta.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            if (strings.isArabic) "مغلق" else "Closed",
                            style = MaterialTheme.typography.labelSmall,
                            color = rysal.bubbleMeta,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = buildString {
                    append(if (poll.allowMultiple) (if (strings.isArabic) "متعدد الاختيارات" else "Multiple choice") else (if (strings.isArabic) "اختيار واحد" else "Single choice"))
                    if (hideResults) append(if (strings.isArabic) " • النتائج مخفية حتى الإغلاق" else " • Results hidden")
                    append(" • $totalVoters ${if (strings.isArabic) "مشارك" else "voters"}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = rysal.bubbleMeta
            )
            poll.options.forEachIndexed { idx, opt ->
                val count = poll.votesByUid.values.count { list -> list.any { it.toInt() == idx } }
                val ratio = if (hideResults) 0f else count.toFloat() / totalMarks.toFloat()
                val selected = idx in myVotes
                Surface(
                    color = if (selected) rysal.accentSoftBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            if (selected) 1.2.dp else 0.6.dp,
                            if (selected) rysal.accent else rysal.dividerSubtle,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable(enabled = !poll.closed) { onVote(idx) }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (selected) Icons.Rounded.Check else Icons.Rounded.HowToVote,
                                null,
                                tint = if (selected) rysal.accentStrong else rysal.bubbleMeta,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(opt, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            if (!hideResults) {
                                Text(
                                    "$count",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = rysal.accentStrong
                                )
                            }
                        }
                        if (!hideResults) {
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = rysal.accent,
                                trackColor = rysal.dividerSubtle,
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
            }
            if (canClose && !poll.closed) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClose) {
                        Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (strings.isArabic) "إغلاق وإظهار النتائج" else "Close & show results")
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePollDialog(
    onDismiss: () -> Unit,
    onCreate: (question: String, options: List<String>, allowMultiple: Boolean, hideResults: Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var allowMultiple by remember { mutableStateOf(false) }
    var hideResults by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                if (strings.isArabic) "إنشاء استطلاع رأي" else "Create Poll",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it.take(200) },
                    label = { Text(if (strings.isArabic) "السؤال" else "Question") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("poll_question_input")
                )
                options.forEachIndexed { idx, value ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = value,
                            onValueChange = { options[idx] = it.take(80) },
                            label = { Text(if (strings.isArabic) "خيار ${idx + 1}" else "Option ${idx + 1}") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        if (options.size > 2) {
                            IconButton(onClick = { options.removeAt(idx) }) {
                                Icon(Icons.Rounded.Delete, null, tint = CrimsonDanger)
                            }
                        }
                    }
                }
                if (options.size < 6) {
                    TextButton(onClick = { options.add("") }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (strings.isArabic) "إضافة خيار" else "Add option")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(if (strings.isArabic) "السماح بأكثر من اختيار" else "Allow multiple", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = allowMultiple, onCheckedChange = { allowMultiple = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(if (strings.isArabic) "إخفاء النتائج حتى الإغلاق" else "Hide results until closed", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = hideResults, onCheckedChange = { hideResults = it })
                }
            }
        },
        confirmButton = {
            val validOpts = options.map { it.trim() }.filter { it.isNotBlank() }
            Button(
                onClick = { onCreate(question, validOpts, allowMultiple, hideResults) },
                enabled = question.trim().length >= 2 && validOpts.size >= 2,
                modifier = Modifier.testTag("create_poll_confirm")
            ) {
                Text(if (strings.isArabic) "نشر" else "Post")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun GroupManagementDialog(
    conversation: Conversation,
    myUid: String,
    joinRequests: List<GroupJoinRequest>,
    adminLogs: List<GroupAdminLog>,
    violations: List<GroupViolation>,
    onDismiss: () -> Unit,
    onUpdatePermissions: (canSend: Boolean, canEditInfo: Boolean, canAdd: Boolean, requireApproval: Boolean, antiSpam: Boolean) -> Unit,
    onEditAnnouncement: () -> Unit,
    onPromoteMember: (uid: String, makeAdmin: Boolean) -> Unit,
    onKickMember: (uid: String) -> Unit,
    onApproveRequest: (GroupJoinRequest) -> Unit,
    onRejectRequest: (GroupJoinRequest) -> Unit,
    onReviewViolation: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    val isAdmin = myUid in conversation.adminUids || myUid == conversation.ownerUid
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        if (strings.isArabic) "الصلاحيات" else "Perms",
        if (strings.isArabic) "الأعضاء" else "Members",
        if (strings.isArabic) "الطلبات (${joinRequests.size})" else "Joins (${joinRequests.size})",
        if (strings.isArabic) "السجل" else "Logs",
        if (strings.isArabic) "مخالفات" else "Violations"
    )
    var canSend by remember(conversation.permMembersCanSend) { mutableStateOf(conversation.permMembersCanSend) }
    var canEdit by remember(conversation.permMembersCanEditInfo) { mutableStateOf(conversation.permMembersCanEditInfo) }
    var canAdd by remember(conversation.permMembersCanAddMembers) { mutableStateOf(conversation.permMembersCanAddMembers) }
    var requireApproval by remember(conversation.permRequireJoinApproval) { mutableStateOf(conversation.permRequireJoinApproval) }
    var antiSpam by remember(conversation.permAntiSpamEnabled) { mutableStateOf(conversation.permAntiSpamEnabled) }
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AdminPanelSettings, null, tint = rysal.accentStrong)
                Text(if (strings.isArabic) "إدارة المجموعة المتقدمة" else "Group Admin", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(tabs.indices.toList()) { i ->
                        FilterChip(
                            selected = selectedTab == i,
                            onClick = { selectedTab = i },
                            label = { Text(tabs[i], maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = rysal.accent,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
                HorizontalDivider(color = rysal.dividerSubtle)
                when (selectedTab) {
                    0 -> {
                        if (!isAdmin) {
                            Text(if (strings.isArabic) "تعديل الصلاحيات متاح لمشرفي المجموعة فقط." else "Only admins can edit permissions.")
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                PermSwitchRow(if (strings.isArabic) "الأعضاء يمكنهم الإرسال" else "Members can send", canSend) { canSend = it }
                                PermSwitchRow(if (strings.isArabic) "الأعضاء يمكنهم تعديل البيانات" else "Members can edit info", canEdit) { canEdit = it }
                                PermSwitchRow(if (strings.isArabic) "الأعضاء يمكنهم الإضافة" else "Members can add", canAdd) { canAdd = it }
                                PermSwitchRow(if (strings.isArabic) "موافقة المشرف للانضمام" else "Require join approval", requireApproval) { requireApproval = it }
                                PermSwitchRow(if (strings.isArabic) "حماية تلقائية من السبام والروابط" else "Auto anti-spam guard", antiSpam) { antiSpam = it }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    TextButton(onClick = onEditAnnouncement) {
                                        Icon(Icons.Rounded.Campaign, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (strings.isArabic) "تعديل الإعلان" else "Announcement")
                                    }
                                    Button(
                                        onClick = { onUpdatePermissions(canSend, canEdit, canAdd, requireApproval, antiSpam) },
                                        colors = ButtonDefaults.buttonColors(containerColor = rysal.accent)
                                    ) {
                                        Text(if (strings.isArabic) "حفظ" else "Save")
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(conversation.memberUids, key = { it }) { memberUid ->
                                val memberName = conversation.participantNames[memberUid] ?: memberUid
                                val isOwner = memberUid == conversation.ownerUid
                                val memberIsAdmin = memberUid in conversation.adminUids || isOwner
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LuxuryAvatar(name = memberName, size = 34.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(memberName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            when {
                                                isOwner -> if (strings.isArabic) "المؤسس" else "Founder"
                                                memberIsAdmin -> if (strings.isArabic) "مشرف" else "Admin"
                                                else -> if (strings.isArabic) "عضو" else "Member"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (memberIsAdmin) rysal.accentStrong else rysal.bubbleMeta
                                        )
                                    }
                                    if (isAdmin && !isOwner && memberUid != myUid) {
                                        TextButton(onClick = { onPromoteMember(memberUid, !memberIsAdmin) }) {
                                            Text(if (memberIsAdmin) (if (strings.isArabic) "تنزيل" else "Demote") else (if (strings.isArabic) "ترقية" else "Promote"))
                                        }
                                        IconButton(onClick = { onKickMember(memberUid) }) {
                                            Icon(Icons.Rounded.Delete, null, tint = CrimsonDanger, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        if (joinRequests.isEmpty()) {
                            Text(if (strings.isArabic) "لا توجد طلبات انضمام معلقة." else "No pending join requests.")
                        } else {
                            LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(joinRequests, key = { it.id }) { req ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.PersonAdd, null, tint = rysal.accentStrong)
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(req.requesterName, fontWeight = FontWeight.SemiBold)
                                            Text("@${req.requesterUsername}", style = MaterialTheme.typography.labelSmall, color = rysal.bubbleMeta)
                                        }
                                        IconButton(onClick = { onApproveRequest(req) }) {
                                            Icon(Icons.Rounded.Check, null, tint = rysal.accentStrong)
                                        }
                                        IconButton(onClick = { onRejectRequest(req) }) {
                                            Icon(Icons.Rounded.Close, null, tint = CrimsonDanger)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        if (adminLogs.isEmpty()) {
                            Text(if (strings.isArabic) "لا توجد عمليات مسجلة بعد." else "No admin actions logged yet.")
                        } else {
                            LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(adminLogs, key = { it.id }) { log ->
                                    Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), shape = RoundedCornerShape(10.dp)) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.History, null, tint = rysal.accentStrong, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("${log.actorName} • ${log.action}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                                Spacer(Modifier.weight(1f))
                                                log.createdAt?.toDate()?.let { Text(fmt.format(it), style = MaterialTheme.typography.labelSmall, color = rysal.bubbleMeta) }
                                            }
                                            if (log.details.isNotBlank()) {
                                                Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    4 -> {
                        if (violations.isEmpty()) {
                            Text(if (strings.isArabic) "سجل المخالفات نظيف." else "No violations recorded.")
                        } else {
                            LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(violations, key = { it.id }) { v ->
                                    Surface(color = CrimsonDanger.copy(alpha = 0.08f), shape = RoundedCornerShape(10.dp)) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.Gavel, null, tint = CrimsonDanger, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("${v.userName} • ${v.reason}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = CrimsonDanger, modifier = Modifier.weight(1f))
                                                if (!v.reviewed && isAdmin) {
                                                    TextButton(onClick = { onReviewViolation(v.id) }) {
                                                        Text(if (strings.isArabic) "تمت" else "Done")
                                                    }
                                                }
                                            }
                                            if (v.snippet.isNotBlank()) {
                                                Text(v.snippet, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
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
private fun PermSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
