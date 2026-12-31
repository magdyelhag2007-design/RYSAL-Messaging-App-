package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AccountStatus
import com.example.data.model.Conversation
import com.example.data.model.OwnerLock
import com.example.data.model.ReportStatus
import com.example.data.model.SystemConfig
import com.example.data.model.UserProfile
import com.example.data.model.VerifiedRegistry
import com.example.data.model.normalizeUsername
import com.example.ui.components.LuxuryAvatar
import com.example.ui.components.OriginalOwnerLabel
import com.example.ui.components.OwnerBadgeChip
import com.example.ui.components.RysalGoldButton
import com.example.ui.components.VerifiedBlueTick
import com.example.ui.components.formatDateTimeFull
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LocalRysalColors
import com.example.ui.theme.WaGreenAction
import com.example.ui.theme.WaGreenBright
import com.example.ui.theme.WaGreenPrimary
import com.example.ui.viewmodel.OwnerAdminViewModel

@Composable
fun OwnerAdminDashboardScreen(
    adminVm: OwnerAdminViewModel,
    ownerLock: OwnerLock?,
    systemConfig: SystemConfig?,
    ownerGroups: List<Conversation> = emptyList(),
    iceProbeResult: com.example.data.calls.IceProbeResult = com.example.data.calls.IceProbeResult(),
    turnUrlInitial: String = "",
    turnUserInitial: String = "",
    turnCredInitial: String = "",
    onSaveTurnConfig: (url: String, user: String, cred: String) -> Unit = { _, _, _ -> },
    onRunIceProbe: () -> Unit = {},
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val stats by adminVm.stats.collectAsStateWithLifecycle()
    val users by adminVm.users.collectAsStateWithLifecycle()
    val reports by adminVm.reports.collectAsStateWithLifecycle()
    val releases by adminVm.releases.collectAsStateWithLifecycle()
    val auditLogs by adminVm.auditLogs.collectAsStateWithLifecycle()
    val verifiedRegistry by adminVm.verifiedRegistry.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        adminVm.feedback.collect { onNotify(it) }
    }

    OwnerAdminDashboardContent(
        stats = stats,
        users = users,
        reports = reports,
        releases = releases,
        auditLogs = auditLogs,
        verifiedRegistry = verifiedRegistry,
        ownerLock = ownerLock,
        systemConfig = systemConfig,
        ownerGroups = ownerGroups,
        iceProbeResult = iceProbeResult,
        turnUrlInitial = turnUrlInitial,
        turnUserInitial = turnUserInitial,
        turnCredInitial = turnCredInitial,
        onSaveTurnConfig = onSaveTurnConfig,
        onRunIceProbe = onRunIceProbe,
        onSetUserStatus = { uid, st -> adminVm.setUserStatus(uid, st) },
        onSetUserVerified = { targetUid, targetUname, verified ->
            adminVm.setUserVerified(targetUid, targetUname, verified, ownerLock?.ownerUid.orEmpty())
        },
        onUpdateReportStatus = { id, st -> adminVm.updateReportStatus(id, st) },
        onUpdateSystemConfig = { cfg, regOpen -> adminVm.updateSystemConfig(cfg, regOpen) },
        onPublishRelease = { vc, vn, cl, url, sha, mand -> adminVm.publishRelease(vc, vn, cl, url, sha, mand) },
        onToggleReleaseActive = { adminVm.toggleReleaseActive(it) },
        onBack = onBack
    )
}

@Composable
fun OwnerAdminDashboardContent(
    stats: com.example.data.model.OwnerDashboardStats,
    users: List<UserProfile>,
    reports: List<com.example.data.model.ReportItem>,
    releases: List<com.example.data.model.AppRelease>,
    auditLogs: List<com.example.data.model.AuditLog>,
    verifiedRegistry: VerifiedRegistry,
    ownerLock: OwnerLock?,
    systemConfig: SystemConfig?,
    ownerGroups: List<Conversation> = emptyList(),
    iceProbeResult: com.example.data.calls.IceProbeResult = com.example.data.calls.IceProbeResult(),
    turnUrlInitial: String = "",
    turnUserInitial: String = "",
    turnCredInitial: String = "",
    onSaveTurnConfig: (url: String, user: String, cred: String) -> Unit = { _, _, _ -> },
    onRunIceProbe: () -> Unit = {},
    onSetUserStatus: (String, AccountStatus) -> Unit = { _, _ -> },
    onSetUserVerified: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onUpdateReportStatus: (String, ReportStatus) -> Unit = { _, _ -> },
    onUpdateSystemConfig: (SystemConfig, Boolean) -> Unit = { _, _ -> },
    onPublishRelease: (Long, String, String, String, String, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onToggleReleaseActive: (com.example.data.model.AppRelease) -> Unit = {},
    onBack: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "الإحصائيات",
        "المستخدمون",
        "التوثيق",
        "المجموعات",
        "البلاغات",
        "النظام",
        "المكالمات (WebRTC)",
        "التحديثات",
        "سجل التدقيق"
    )

    val rysal = LocalRysalColors.current
    val verifiedCount = remember(users, ownerLock?.ownerUid, verifiedRegistry) {
        users.count { u ->
            u.uid == ownerLock?.ownerUid ||
                u.role == "OWNER" ||
                u.uid in verifiedRegistry.verifiedUids ||
                normalizeUsername(u.username) in verifiedRegistry.verifiedUsernames.map { normalizeUsername(it) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Executive WhatsApp Green Hero Banner (zero gold!)
        Box(modifier = Modifier.fillMaxWidth()) {
            val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_owner_banner) else null
            AsyncImage(
                model = R.drawable.img_owner_banner,
                contentDescription = null,
                placeholder = preview,
                error = preview,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Brush.verticalGradient(listOf(Color(0x66004D40), Color(0xDC004D40))))
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("owner_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Text(
                            text = "v${com.example.BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFFD9FDD3),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x44000000))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    OwnerBadgeChip("OWNER ONLY")
                }
                Column(modifier = Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "لوحة تحكم المالك — RYSAL",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                    Text(
                        text = "UID: ${ownerLock?.ownerUid?.take(18) ?: "..."} • صلاحية مقفلة على الخادم • التسجيل: ${if (ownerLock?.registrationOpen == true) "مفتوح" else "مغلق"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFD9FDD3)
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OwnerHeroStatPill("المستخدمون", "${stats.totalUsers}", Modifier.weight(1f))
                        OwnerHeroStatPill("الموثّقون", "$verifiedCount", Modifier.weight(1f))
                        OwnerHeroStatPill("المجموعات", "${stats.totalGroups}", Modifier.weight(1f))
                        OwnerHeroStatPill("البلاغات", "${stats.openReports}", Modifier.weight(1f))
                    }
                }
            }
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = if (rysal.isDark) Color(0xFF1F2C34) else WaGreenPrimary,
            contentColor = Color.White,
            edgePadding = 12.dp
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            title,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == idx) Color.White else Color(0xCCFFFFFF)
                        )
                    }
                )
            }
        }

        when (selectedTab) {
            0 -> OwnerStatsTab(stats)
            1 -> OwnerUsersTab(
                users = users,
                ownerUid = ownerLock?.ownerUid.orEmpty(),
                verifiedRegistry = verifiedRegistry,
                onSetStatus = onSetUserStatus
            )
            2 -> OwnerVerificationTab(
                users = users,
                ownerUid = ownerLock?.ownerUid.orEmpty(),
                verifiedRegistry = verifiedRegistry,
                onSetVerified = onSetUserVerified
            )
            3 -> OwnerGroupsTab(
                totalGroupsCreated = stats.totalGroups,
                ownerGroups = ownerGroups
            )
            4 -> OwnerReportsTab(reports = reports, onUpdate = onUpdateReportStatus)
            5 -> OwnerSystemTab(
                systemConfig = systemConfig ?: SystemConfig(),
                registrationOpen = ownerLock?.registrationOpen ?: false,
                onSave = onUpdateSystemConfig
            )
            6 -> OwnerWebRtcTab(
                probe = iceProbeResult,
                initialUrl = turnUrlInitial,
                initialUser = turnUserInitial,
                initialCred = turnCredInitial,
                onSaveTurn = onSaveTurnConfig,
                onRunProbe = onRunIceProbe
            )
            7 -> OwnerReleasesTab(
                releases = releases,
                onPublish = onPublishRelease,
                onToggle = onToggleReleaseActive
            )
            8 -> OwnerAuditTab(auditLogs)
        }
    }
}

@Composable
private fun OwnerHeroStatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x45000000))
            .border(0.7.dp, Color(0x55FFFFFF), RoundedCornerShape(12.dp))
            .padding(horizontal = 4.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = Color.White, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFD9FDD3), maxLines = 1, softWrap = false)
    }
}

@Composable
private fun OwnerVerificationTab(
    users: List<UserProfile>,
    ownerUid: String,
    verifiedRegistry: VerifiedRegistry,
    onSetVerified: (uid: String, username: String, verified: Boolean) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var pendingConfirm by remember { mutableStateOf<Pair<UserProfile, Boolean>?>(null) }

    val isVerified: (UserProfile) -> Boolean = remember(ownerUid, verifiedRegistry) {
        { u ->
            u.uid == ownerUid ||
                u.role == "OWNER" ||
                u.uid in verifiedRegistry.verifiedUids ||
                normalizeUsername(u.username) in verifiedRegistry.verifiedUsernames.map { normalizeUsername(it) }
        }
    }

    val verifiedList = remember(users, ownerUid, verifiedRegistry) {
        users.filter { isVerified(it) }
    }
    val filtered = remember(users, search) {
        if (search.isBlank()) users
        else users.filter {
            it.displayName.contains(search, true) ||
                it.username.contains(search, true) ||
                it.uid.contains(search, true)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF1D9BF0).copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VerifiedBlueTick(size = 20.dp)
                        Text("إدارة التوثيق (العلامة الزرقاء)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "التوثيق محمي على الخادم ولا يُمنح إلا عبر المالك الأصلي (حسابك موثّق دائمًا ولا يمكن إلغاء توثيقه).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "عدد الحسابات الموثقة حاليًا: ${verifiedList.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF1D9BF0),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("ابحث بالاسم أو @اسم المستخدم") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("owner_verify_search_input")
            )
        }
        items(filtered, key = { "ver_${it.uid}" }) { user ->
            val userIsOwner = user.uid == ownerUid || user.role == "OWNER"
            val userVerified = isVerified(user)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LuxuryAvatar(
                        name = user.displayName,
                        size = 46.dp,
                        isOwnerBadge = userIsOwner,
                        avatarBase64 = user.avatarInline
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (userIsOwner) {
                            OriginalOwnerLabel()
                            Spacer(Modifier.height(2.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(user.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                            if (userVerified) VerifiedBlueTick(size = 17.dp)
                        }
                        Text("@${user.username}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (userIsOwner) {
                        Text("موثّق دائمًا", style = MaterialTheme.typography.labelSmall, color = Color(0xFF1D9BF0), fontWeight = FontWeight.Bold)
                    } else {
                        OutlinedButton(
                            onClick = { pendingConfirm = user to !userVerified },
                            modifier = Modifier.testTag("owner_toggle_verify_${user.username}")
                        ) {
                            Text(
                                text = if (userVerified) "إلغاء التوثيق" else "توثيق",
                                color = if (userVerified) CrimsonDanger else Color(0xFF1D9BF0),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    pendingConfirm?.let { (target, grant) ->
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VerifiedBlueTick(size = 20.dp)
                    Text(if (grant) "تأكيد منح التوثيق" else "تأكيد إزالة التوثيق", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    if (grant) "هل تريد منح العلامة الزرقاء للحساب ${target.displayName} (@${target.username})؟ ستظهر فورًا لدى جميع المستخدمين."
                    else "هل تريد إزالة العلامة الزرقاء عن الحساب ${target.displayName} (@${target.username})؟"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetVerified(target.uid, target.username, grant)
                        pendingConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (grant) Color(0xFF1D9BF0) else CrimsonDanger,
                        contentColor = Color.White
                    )
                ) {
                    Text(if (grant) "تأكيد التوثيق" else "تأكيد الإزالة", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun OwnerGroupsTab(
    totalGroupsCreated: Int,
    ownerGroups: List<Conversation>
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth().border(1.dp, EmeraldOnline.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.PrivacyTip, null, tint = EmeraldOnline)
                        Text("الخصوصية الصفرية للمجموعات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "إجمالي المجموعات المُنشأة في النظام (عداد آمن بدون محتوى): $totalGroupsCreated",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = LocalRysalColors.current.accentStrong
                    )
                    Text(
                        "حفاظًا على خصوصية الأعضاء، لا توجد أي ثغرة أو باب خلفي لقراءة رسائل المجموعات الخاصة التي لست عضوًا فيها. تظهر أدناه فقط المجموعات التي تشارك فيها (بيانات وصفية فقط).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (ownerGroups.isEmpty()) {
            item {
                Text("لا توجد مجموعات تشارك فيها حاليًا.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(ownerGroups, key = { "og_${it.id}" }) { grp ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(grp.title.ifBlank { "مجموعة" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "الأعضاء: ${grp.memberUids.size} • المشرفون: ${grp.adminUids.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldOnline
                        )
                        Text(
                            "تاريخ الإنشاء: ${formatDateTimeFull(grp.createdAt?.toDate())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerWebRtcTab(
    probe: com.example.data.calls.IceProbeResult,
    initialUrl: String,
    initialUser: String,
    initialCred: String,
    onSaveTurn: (String, String, String) -> Unit,
    onRunProbe: () -> Unit
) {
    var turnUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var turnUser by remember(initialUser) { mutableStateOf(initialUser) }
    var turnCred by remember(initialCred) { mutableStateOf(initialCred) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth().border(1.dp, EmeraldOnline.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("اختبار شبكة المكالمات الحقيقي (STUN / TURN)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalRysalColors.current.accentStrong)
                    Text(
                        "يُجري فحص WebRTC حقيقي على هذا الجهاز لجمع مرشحي host وsrflx (STUN) وrelay (TURN) وقياس زمن الاستجابة الفعلي.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "الوضع النشط: ${probe.modeLabel}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (probe.relayCount > 0 || probe.modeLabel.contains("TURN")) EmeraldOnline else MaterialTheme.colorScheme.onSurface
                    )
                    if (probe.completedAtMs > 0L) {
                        Text(
                            text = if (probe.error != null) "خطأ: ${probe.error}"
                            else "النتيجة الفعلية: host=${probe.hostCount} • srflx(STUN)=${probe.srflxCount} • relay(TURN)=${probe.relayCount} • ${probe.durationMs}ms",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (probe.error != null) CrimsonDanger else if (probe.relayCount > 0 || probe.srflxCount > 0) EmeraldOnline else WaGreenPrimary
                        )
                    }
                    RysalGoldButton(
                        text = if (probe.inProgress) "جاري الفحص الفعلي..." else "تشغيل فحص WebRTC الآن",
                        onClick = onRunProbe,
                        enabled = !probe.inProgress,
                        modifier = Modifier.fillMaxWidth().testTag("owner_run_ice_probe_button")
                    )
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("إعداد خادم TURN المحلي (اختياري بعد موافقتك)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalRysalColors.current.accentStrong)
                    Text(
                        "يُحفظ محليًا على جهازك فقط (لا تُكتب أي كلمات سر في الكود). الصيغة: turn:host:3478 أو turns:host:5349?transport=tcp",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = turnUrl,
                        onValueChange = { turnUrl = it },
                        label = { Text("TURN Server URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnUser,
                        onValueChange = { turnUser = it },
                        label = { Text("TURN Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnCred,
                        onValueChange = { turnCred = it },
                        label = { Text("TURN Credential") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    RysalGoldButton(
                        text = "حفظ وتفعيل إعداد TURN على هذا الجهاز",
                        onClick = { onSaveTurn(turnUrl, turnUser, turnCred) },
                        modifier = Modifier.fillMaxWidth().testTag("owner_save_turn_button")
                    )
                }
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("الترجمة الفورية للمكالمات — إفصاح التكلفة واللغات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalRysalColors.current.accentStrong)
                    Text(
                        "اللغات المهيأة في الواجهة: العربية، الإنجليزية، الفرنسية، التركية، الإسبانية.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "لا يوجد أي مزوّد ترجمة سحابي مدفوع مفعّل حاليًا بدون موافقة المالك. عند رغبتك في التفعيل الكامل مستقبلًا (مثل Cloud Speech-to-Text + Translation)، تُحسب التكلفة حسب عدد الدقائق عبر فاتورة المزوّد الخارجي.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerStatsTab(stats: com.example.data.model.OwnerDashboardStats) {
    val cards = listOf(
        "إجمالي المستخدمين" to "${stats.totalUsers}",
        "المستخدمون النشطون" to "${stats.activeUsers}",
        "جدد اليوم" to "${stats.newToday}",
        "جدد الأسبوع" to "${stats.newWeek}",
        "جدد الشهر" to "${stats.newMonth}",
        "المحادثات" to "${stats.totalConversations}",
        "المجموعات" to "${stats.totalGroups}",
        "الرسائل النصية" to "${stats.totalMessages}",
        "الرسائل الصوتية" to "${stats.totalVoice}",
        "الصور والفيديو" to "${stats.totalMedia}",
        "الملفات" to "${stats.totalFiles}",
        "القصص" to "${stats.totalStories}",
        "بلاغات مفتوحة" to "${stats.openReports}",
        "أخطاء الإرسال" to "${stats.sendErrors}"
    )

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth().border(1.dp, EmeraldOnline.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PrivacyTip, null, tint = EmeraldOnline)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "حماية الخصوصية مفعّلة: لا تُعرض أي رسائل خاصة أو تسجيلات صوتية أو صور شخصية داخل لوحة المالك.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        items(cards.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { (label, value) ->
                    val rysal = LocalRysalColors.current
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, rysal.accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp)),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = if (rysal.isDark) 0.dp else 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(value, style = MaterialTheme.typography.headlineMedium, color = rysal.accentStrong, fontWeight = FontWeight.ExtraBold)
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OwnerUsersTab(
    users: List<UserProfile>,
    ownerUid: String,
    verifiedRegistry: VerifiedRegistry,
    onSetStatus: (String, AccountStatus) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(users, search) {
        if (search.isBlank()) users
        else users.filter {
            it.username.contains(search, true) ||
                it.displayName.contains(search, true) ||
                it.uid.contains(search, true)
        }
    }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("بحث بالاسم أو @اليوزر نيم أو UID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.uid }) { user ->
                val isOwnerUser = user.uid == ownerUid || user.role == "OWNER"
                val isVer = isOwnerUser || user.uid in verifiedRegistry.verifiedUids ||
                    normalizeUsername(user.username) in verifiedRegistry.verifiedUsernames.map { normalizeUsername(it) }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LuxuryAvatar(
                                name = user.displayName,
                                size = 44.dp,
                                isOwnerBadge = isOwnerUser,
                                avatarBase64 = user.avatarInline
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                if (isOwnerUser) {
                                    OriginalOwnerLabel()
                                    Spacer(Modifier.height(2.dp))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${user.displayName} (@${user.username})", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                    if (isVer) VerifiedBlueTick(size = 16.dp)
                                }
                                Text("UID: ${user.uid.take(18)}... • v${user.appVersionCode}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                user.role,
                                color = if (isOwnerUser) LocalRysalColors.current.accentStrong else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "الحالة: ${user.accountStatus}",
                                color = when (user.statusEnum) {
                                    AccountStatus.ACTIVE -> EmeraldOnline
                                    AccountStatus.SUSPENDED -> WaGreenPrimary
                                    AccountStatus.BANNED -> CrimsonDanger
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (user.role != "OWNER") {
                                Row {
                                    if (user.statusEnum != AccountStatus.ACTIVE) {
                                        TextButton(onClick = { onSetStatus(user.uid, AccountStatus.ACTIVE) }) {
                                            Text("تفعيل", color = EmeraldOnline)
                                        }
                                    } else {
                                        TextButton(onClick = { onSetStatus(user.uid, AccountStatus.SUSPENDED) }) {
                                            Text("تعطيل", color = WaGreenPrimary)
                                        }
                                        TextButton(onClick = { onSetStatus(user.uid, AccountStatus.BANNED) }) {
                                            Text("حظر", color = CrimsonDanger)
                                        }
                                    }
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
private fun OwnerReportsTab(
    reports: List<com.example.data.model.ReportItem>,
    onUpdate: (String, ReportStatus) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (reports.isEmpty()) {
            item { Text("لا توجد بلاغات مسجلة حاليًا.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(reports, key = { it.id }) { rep ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("ضد @${rep.targetUsername} • ${rep.status}", color = LocalRysalColors.current.accentStrong, fontWeight = FontWeight.Bold)
                    Text("السبب: ${rep.reason}", style = MaterialTheme.typography.bodyMedium)
                    if (rep.details.isNotBlank()) Text(rep.details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row {
                        TextButton(onClick = { onUpdate(rep.id, ReportStatus.REVIEWING) }) { Text("مراجعة", color = WaGreenPrimary) }
                        TextButton(onClick = { onUpdate(rep.id, ReportStatus.RESOLVED) }) { Text("تم الحل", color = EmeraldOnline) }
                        TextButton(onClick = { onUpdate(rep.id, ReportStatus.DISMISSED) }) { Text("رفض", color = CrimsonDanger) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerSystemTab(
    systemConfig: SystemConfig,
    registrationOpen: Boolean,
    onSave: (SystemConfig, Boolean) -> Unit
) {
    var maint by remember(systemConfig.maintenanceMode) { mutableStateOf(systemConfig.maintenanceMode) }
    var regOpen by remember(registrationOpen) { mutableStateOf(registrationOpen) }
    var maxMb by remember(systemConfig.maxFileSizeMb) { mutableStateOf(systemConfig.maxFileSizeMb.toString()) }
    var announcement by remember(systemConfig.announcement) { mutableStateOf(systemConfig.announcement) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("فتح التسجيل العام للمستخدمين", style = MaterialTheme.typography.titleMedium)
                            Text("كل حساب جديد بعدك يحصل على USER فقط", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = regOpen, onCheckedChange = { regOpen = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("وضع الصيانة", style = MaterialTheme.typography.titleMedium)
                            Text("إظهار تنبيه الصيانة للمستخدمين", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = maint, onCheckedChange = { maint = it })
                    }
                    OutlinedTextField(
                        value = maxMb,
                        onValueChange = { maxMb = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("الحد الأقصى لحجم الملفات (MB)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = announcement,
                        onValueChange = { announcement = it.take(500) },
                        label = { Text("إعلان عام يظهر في أعلى المحادثات") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    RysalGoldButton(
                        text = "حفظ إعدادات النظام",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            onSave(
                                systemConfig.copy(
                                    maintenanceMode = maint,
                                    maxFileSizeMb = maxMb.toLongOrNull()?.coerceIn(1L, 100L) ?: 25L,
                                    announcement = announcement
                                ),
                                regOpen
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerReleasesTab(
    releases: List<com.example.data.model.AppRelease>,
    onPublish: (Long, String, String, String, String, Boolean) -> Unit,
    onToggle: (com.example.data.model.AppRelease) -> Unit
) {
    var showPublish by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            RysalGoldButton(text = "+ نشر إصدار APK جديد", onClick = { showPublish = true }, modifier = Modifier.fillMaxWidth())
        }
        items(releases, key = { it.id }) { rel ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${rel.versionName} (Code ${rel.versionCode})", color = LocalRysalColors.current.accentStrong, fontWeight = FontWeight.Bold)
                        Text(if (rel.active) "نشط" else "متوقف", color = if (rel.active) EmeraldOnline else CrimsonDanger)
                    }
                    Text(rel.changelog, style = MaterialTheme.typography.bodyMedium)
                    Text("SHA-256: ${rel.sha256}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (rel.mandatory) Text("تحديث إجباري", color = WaGreenPrimary, style = MaterialTheme.typography.labelSmall)
                    OutlinedButton(onClick = { onToggle(rel) }) {
                        Text(if (rel.active) "إيقاف الإصدار" else "إعادة تفعيل", color = LocalRysalColors.current.accentStrong)
                    }
                }
            }
        }
    }

    if (showPublish) {
        var vc by remember { mutableStateOf("3") }
        var vn by remember { mutableStateOf("2.2.0") }
        var changelog by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        var sha by remember { mutableStateOf("") }
        var mandatory by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showPublish = false },
            title = { Text("نشر تحديث APK جديد", color = LocalRysalColors.current.accentStrong, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = vc, onValueChange = { vc = it.filter { c -> c.isDigit() } }, label = { Text("Version Code") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = vn, onValueChange = { vn = it }, label = { Text("Version Name") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = changelog, onValueChange = { changelog = it }, label = { Text("سجل التغييرات") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("رابط التنزيل الآمن HTTPS") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = sha, onValueChange = { sha = it }, label = { Text("بصمة SHA-256 للتحقق") }, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("تحديث إجباري")
                        Switch(checked = mandatory, onCheckedChange = { mandatory = it })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onPublish(vc.toLongOrNull() ?: 2L, vn, changelog, url, sha, mandatory)
                    showPublish = false
                }) { Text("نشر", color = LocalRysalColors.current.accentStrong, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showPublish = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun OwnerAuditTab(logs: List<com.example.data.model.AuditLog>) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (logs.isEmpty()) {
            item { Text("سجل التدقيق فارغ.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(logs, key = { it.id }) { log ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(log.action, color = LocalRysalColors.current.accentStrong, fontWeight = FontWeight.Bold)
                        Text(log.result, color = if (log.result == "SUCCESS") EmeraldOnline else CrimsonDanger, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("Actor: ${log.actorUid.take(18)}... • Target: ${log.targetId.take(18)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (log.details.isNotBlank()) Text(log.details, style = MaterialTheme.typography.bodyMedium)
                    Text(formatDateTimeFull(log.createdAt?.toDate()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
