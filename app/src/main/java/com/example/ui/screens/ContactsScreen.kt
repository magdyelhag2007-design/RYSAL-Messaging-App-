package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.LocalAppStrings
import com.example.data.firebase.PeerDirectoryState
import com.example.data.model.ContactEntry
import com.example.data.model.ContactRelation
import com.example.data.model.FriendRequest
import com.example.data.model.FriendRequestStatus
import com.example.data.model.UserProfile
import com.example.data.model.UsernameIndex
import com.example.data.security.SecurityGuard
import com.example.ui.components.IdentityMatrixCard
import com.example.ui.components.LuxuryAvatar
import com.example.ui.components.OriginalOwnerLabel
import com.example.ui.components.RysalGoldButton
import com.example.ui.components.VerifiedBlueTick
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalRysalColors

@Composable
fun ContactsScreen(
    me: UserProfile,
    contacts: List<ContactEntry>,
    requests: List<FriendRequest>,
    searchLoading: Boolean,
    searchResult: UsernameIndex?,
    searchMessage: String?,
    onSearchExact: (String) -> Unit,
    onSendRequest: (UsernameIndex) -> Unit,
    onRespondRequest: (FriendRequest, Boolean) -> Unit,
    onOpenChat: (ContactEntry) -> Unit,
    onToggleBlock: (ContactEntry) -> Unit,
    onUnfriend: (ContactEntry) -> Unit,
    peerDir: PeerDirectoryState = PeerDirectoryState(),
    onCancelRequest: (FriendRequest) -> Unit = {},
    busyActionIds: Set<String> = emptySet(),
    onClearSearch: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var showQrDialog by remember { mutableStateOf(false) }

    val incoming = remember(requests, me.uid) {
        requests.filter { it.toUid == me.uid && it.statusEnum == FriendRequestStatus.PENDING }
    }
    val outgoing = remember(requests, me.uid) {
        requests.filter { it.fromUid == me.uid && it.statusEnum == FriendRequestStatus.PENDING }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 84.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = strings.tabContacts,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "@${me.username}",
                        style = MaterialTheme.typography.labelSmall,
                        color = rysal.accent
                    )
                }
                IconButton(
                    onClick = { showQrDialog = true },
                    modifier = Modifier.testTag("show_qr_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(rysal.accentSoftBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.QrCode2,
                            contentDescription = strings.myIdentityQr,
                            tint = rysal.accentStrong,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Official Sole OWNER Card — ONLY profile displayed automatically on first open! (Zero other listings/suggestions)
        val ownerCard = peerDir.ownerCard
        if (ownerCard != null && ownerCard.uid != me.uid) {
            item(key = "official_owner_card") {
                val isFriendWithOwner = contacts.any { it.friendUid == ownerCard.uid }
                val pendingToOwner = outgoing.firstOrNull { it.toUid == ownerCard.uid }
                val incomingFromOwner = incoming.firstOrNull { it.fromUid == ownerCard.uid }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .border(1.3.dp, Color(0xFF008069).copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                        .testTag("official_owner_discovery_card"),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LuxuryAvatar(
                            name = ownerCard.displayName,
                            size = 54.dp,
                            isOwnerBadge = true,
                            avatarBase64 = peerDir.avatarFor(ownerCard.uid)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            OriginalOwnerLabel(label = if (strings.isArabic) "المالك الأصلي" else "Original Owner")
                            Spacer(Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    ownerCard.displayName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                VerifiedBlueTick(size = 17.dp)
                            }
                            Text(
                                "@${ownerCard.username}",
                                color = rysal.accentStrong,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        when {
                            isFriendWithOwner -> Text(
                                if (strings.isArabic) "صديق" else "Friend",
                                color = EmeraldOnline,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            pendingToOwner != null -> {
                                val busy = "req_${pendingToOwner.id}" in busyActionIds
                                OutlinedButton(
                                    onClick = { onCancelRequest(pendingToOwner) },
                                    enabled = !busy,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.6f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonDanger),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("cancel_owner_request_button")
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = CrimsonDanger)
                                    } else {
                                        Text(strings.cancelRequest, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            incomingFromOwner != null -> {
                                val busy = "req_${incomingFromOwner.id}" in busyActionIds
                                Button(
                                    onClick = { onRespondRequest(incomingFromOwner, true) },
                                    enabled = !busy,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline, contentColor = Color.White),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(strings.accept, fontWeight = FontWeight.Bold)
                                }
                            }
                            else -> {
                                val busy = "send_${ownerCard.uid}" in busyActionIds
                                Button(
                                    onClick = { onSendRequest(ownerCard) },
                                    enabled = !busy,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = Color.White),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("add_official_owner_button")
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                    } else {
                                        Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (strings.isArabic) "إضافة" else "Add", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Exact @username Search Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .border(0.8.dp, rysal.accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp)),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(rysal.accentSoftBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = rysal.accentStrong, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = strings.searchByUsernameOnly,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.noSuggestionsBanner,
                                style = MaterialTheme.typography.labelSmall,
                                color = rysal.bubbleMeta,
                                lineHeight = 15.sp
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = {
                                val sanitized = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '@' }.take(25)
                                if (sanitized != query) {
                                    query = sanitized
                                    if (searchResult != null || searchMessage != null) {
                                        onClearSearch()
                                    }
                                }
                            },
                            placeholder = { Text(strings.exactUsernameHint) },
                            leadingIcon = {
                                Icon(Icons.Rounded.AlternateEmail, null, tint = rysal.accent)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exact_username_search_input")
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { onSearchExact(query) },
                            enabled = query.removePrefix("@").length >= 3 && !searchLoading,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("exact_username_search_button")
                        ) {
                            if (searchLoading) {
                                CircularProgressIndicator(
                                    Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = strings.searchAction)
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = !searchMessage.isNullOrBlank(),
                        enter = expandVertically() + fadeIn()
                    ) {
                        Text(
                            text = searchMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = searchResult != null,
                        enter = expandVertically() + fadeIn()
                    ) {
                        searchResult?.let { result ->
                            val impersonation = remember(result, peerDir) {
                                SecurityGuard.checkImpersonation(result.uid, result.username, result.displayName, peerDir)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(rysal.accentSoftBg.copy(alpha = if (rysal.isDark) 0.65f else 0.75f))
                                    .border(0.8.dp, rysal.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val resIsOwner = peerDir.isOriginalOwner(result.uid, result.username)
                                val resIsVerified = peerDir.isVerified(result.uid, result.username)
                                LuxuryAvatar(
                                    name = result.displayName,
                                    size = 48.dp,
                                    isOwnerBadge = resIsOwner,
                                    avatarBase64 = peerDir.avatarFor(result.uid)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    if (resIsOwner) {
                                        OriginalOwnerLabel(label = if (strings.isArabic) "المالك الأصلي" else "Original Owner")
                                        Spacer(Modifier.height(2.dp))
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            result.displayName,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (resIsVerified) VerifiedBlueTick(size = 16.dp)
                                    }
                                    Text(
                                        "@${result.username}",
                                        color = rysal.accentStrong,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (result.bio.isNotBlank()) {
                                        Text(
                                            result.bio,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                val alreadyFriend = contacts.any { it.friendUid == result.uid }
                                val alreadyPending = outgoing.firstOrNull { it.toUid == result.uid }
                                val alreadyIncoming = incoming.firstOrNull { it.fromUid == result.uid }
                                when {
                                    result.uid == me.uid -> Text(
                                        if (strings.isArabic) "أنت" else "You",
                                        color = rysal.accentStrong,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    alreadyFriend -> Text(
                                        if (strings.isArabic) "صديق" else "Friend",
                                        color = EmeraldOnline,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    alreadyPending != null -> {
                                        val busy = "req_${alreadyPending.id}" in busyActionIds
                                        OutlinedButton(
                                            onClick = { onCancelRequest(alreadyPending) },
                                            enabled = !busy,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.6f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonDanger),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("cancel_searched_request_button")
                                        ) {
                                            if (busy) {
                                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = CrimsonDanger)
                                            } else {
                                                Text(strings.cancelRequest, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    alreadyIncoming != null -> {
                                        val busy = "req_${alreadyIncoming.id}" in busyActionIds
                                        Button(
                                            onClick = { onRespondRequest(alreadyIncoming, true) },
                                            enabled = !busy,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = EmeraldOnline,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("accept_searched_request_button")
                                        ) {
                                            Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(strings.accept, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    else -> {
                                        val busy = "send_${result.uid}" in busyActionIds
                                        Button(
                                            onClick = { onSendRequest(result) },
                                            enabled = !busy,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = GoldPrimary,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("send_friend_request_button")
                                        ) {
                                            if (busy) {
                                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                            } else {
                                                Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (strings.isArabic) "إضافة" else "Add", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                            if (impersonation != null && !peerDir.isOriginalOwner(result.uid, result.username)) {
                                Surface(
                                    color = rysal.accentSoftBg.copy(alpha = if (rysal.isDark) 0.55f else 0.7f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().border(0.9.dp, rysal.accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Warning, null, tint = rysal.accentStrong, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = if (strings.isArabic) impersonation.messageAr else impersonation.messageEn,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
        }

        // Incoming Friend Requests
        if (incoming.isNotEmpty()) {
            item {
                SectionLabelRow(
                    title = strings.incomingRequests,
                    badge = incoming.size,
                    accentColor = rysal.accentStrong
                )
            }
            items(incoming, key = { "in_${it.id}" }) { req ->
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val fromFreshUsername = peerDir.usernameFor(req.fromUid, req.fromUsername)
                        val fromFreshName = peerDir.displayNameFor(req.fromUid, req.fromDisplayName)
                        val reqIsOwner = peerDir.isOriginalOwner(req.fromUid, fromFreshUsername)
                        val reqIsVer = peerDir.isVerified(req.fromUid, fromFreshUsername)
                        LuxuryAvatar(
                            name = fromFreshName,
                            size = 48.dp,
                            isOwnerBadge = reqIsOwner,
                            avatarBase64 = peerDir.avatarFor(req.fromUid, fromFreshUsername)
                        )
                        Spacer(Modifier.width(12.dp))
                        val reqBusy = "req_${req.id}" in busyActionIds
                        Column(modifier = Modifier.weight(1f)) {
                            if (reqIsOwner) {
                                OriginalOwnerLabel(label = if (strings.isArabic) "المالك الأصلي" else "Original Owner")
                                Spacer(Modifier.height(2.dp))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    fromFreshName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (reqIsVer) VerifiedBlueTick(size = 16.dp)
                            }
                            Text(
                                "@$fromFreshUsername",
                                color = rysal.accent,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        IconButton(
                            onClick = { onRespondRequest(req, true) },
                            enabled = !reqBusy,
                            modifier = Modifier.testTag("accept_request_${req.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldOnline.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (reqBusy) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = EmeraldOnline)
                                } else {
                                    Icon(Icons.Rounded.Check, contentDescription = strings.accept, tint = EmeraldOnline, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                        IconButton(
                            onClick = { onRespondRequest(req, false) },
                            enabled = !reqBusy,
                            modifier = Modifier.testTag("reject_request_${req.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(CrimsonDanger.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.reject, tint = CrimsonDanger, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    val reqWarn = remember(req, peerDir) {
                        SecurityGuard.checkImpersonation(req.fromUid, req.fromUsername, req.fromDisplayName, peerDir)
                    }
                    if (reqWarn != null) {
                        Surface(
                            color = rysal.accentSoftBg.copy(alpha = if (rysal.isDark) 0.55f else 0.7f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .border(0.8.dp, rysal.accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        ) {
                            Text(
                                text = if (strings.isArabic) reqWarn.messageAr else reqWarn.messageEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 76.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                }
            }
        }

        // Outgoing Friend Requests
        if (outgoing.isNotEmpty()) {
            item {
                SectionLabelRow(
                    title = strings.outgoingRequests,
                    badge = outgoing.size,
                    accentColor = rysal.bubbleMeta
                )
            }
            items(outgoing, key = { "out_${it.id}" }) { req ->
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val outFreshUsername = peerDir.usernameFor(req.toUid, req.toUsername)
                        val outFreshName = peerDir.displayNameFor(req.toUid, req.toDisplayName)
                        val outIsOwner = peerDir.isOriginalOwner(req.toUid, outFreshUsername)
                        val outIsVer = peerDir.isVerified(req.toUid, outFreshUsername)
                        LuxuryAvatar(
                            name = outFreshName,
                            size = 44.dp,
                            isOwnerBadge = outIsOwner,
                            avatarBase64 = peerDir.avatarFor(req.toUid, outFreshUsername)
                        )
                        Spacer(Modifier.width(12.dp))
                        val outBusy = "req_${req.id}" in busyActionIds
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(outFreshName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                if (outIsVer) VerifiedBlueTick(size = 15.dp)
                            }
                            Text("@$outFreshUsername", color = rysal.accent, style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = strings.pendingRequest,
                                color = rysal.bubbleMeta,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        OutlinedButton(
                            onClick = { onCancelRequest(req) },
                            enabled = !outBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonDanger),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cancel_outgoing_request_${req.id}")
                        ) {
                            if (outBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = CrimsonDanger
                                )
                            } else {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = strings.cancelRequest,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 72.dp), thickness = 0.5.dp, color = rysal.dividerSubtle)
                }
            }
        }

        // Friends List Section
        item {
            SectionLabelRow(
                title = strings.myFriends,
                badge = contacts.size,
                accentColor = rysal.accentStrong
            )
        }

        if (contacts.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(rysal.searchPillBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.PeopleOutline,
                            contentDescription = null,
                            tint = rysal.accent.copy(alpha = 0.7f),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (strings.isArabic) "لا يوجد أصدقاء مضافون بعد. ابحث عن صديقك بـ @اليوزر نيم بالأعلى."
                        else "No friends yet. Search an exact @username above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(contacts, key = { "fr_${it.friendUid}" }) { contact ->
                val isBlocked = contact.relationEnum == ContactRelation.BLOCKED
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isBlocked) { onOpenChat(contact) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val frFreshUsername = peerDir.usernameFor(contact.friendUid, contact.friendUsername)
                        val frFreshName = peerDir.displayNameFor(contact.friendUid, contact.friendDisplayName)
                        val frIsOwner = peerDir.isOriginalOwner(contact.friendUid, frFreshUsername)
                        val frIsVer = peerDir.isVerified(contact.friendUid, frFreshUsername)
                        LuxuryAvatar(
                            name = frFreshName,
                            size = 50.dp,
                            isOwnerBadge = frIsOwner,
                            avatarBase64 = peerDir.avatarFor(contact.friendUid, frFreshUsername)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            if (frIsOwner) {
                                OriginalOwnerLabel(label = if (strings.isArabic) "المالك الأصلي" else "Original Owner")
                                Spacer(Modifier.height(2.dp))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = frFreshName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (frIsVer) VerifiedBlueTick(size = 16.dp)
                            }
                            Text(
                                text = "@$frFreshUsername" + if (isBlocked) " • محظور" else "",
                                color = if (isBlocked) CrimsonDanger else rysal.accent,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        if (!isBlocked) {
                            IconButton(onClick = { onOpenChat(contact) }) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(rysal.accentSoftBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Message,
                                        contentDescription = strings.messageAction,
                                        tint = rysal.accentStrong,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { onToggleBlock(contact) }) {
                            Icon(
                                Icons.Rounded.Block,
                                contentDescription = strings.block,
                                tint = if (isBlocked) EmeraldOnline else rysal.bubbleMeta,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = { onUnfriend(contact) }) {
                            Icon(
                                Icons.Rounded.PersonRemove,
                                contentDescription = strings.unfriend,
                                tint = rysal.bubbleMeta,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 78.dp),
                        thickness = 0.5.dp,
                        color = rysal.dividerSubtle
                    )
                }
            }
        }
    }

    if (showQrDialog) {
        val shareLink = "rysal://user/${me.username}"
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            shape = RoundedCornerShape(26.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.myIdentityQr, color = rysal.accentStrong, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    IdentityMatrixCard(data = shareLink, size = 190.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(me.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("@${me.username}", color = rysal.accentStrong, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(shareLink, style = MaterialTheme.typography.labelSmall, color = rysal.bubbleMeta)
                    Spacer(Modifier.height(16.dp))
                    RysalGoldButton(
                        text = strings.shareLink,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "أضفني على RYSAL عبر اسم المستخدم: @${me.username}\n$shareLink")
                            }
                            context.startActivity(Intent.createChooser(sendIntent, strings.shareLink))
                        }
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showQrDialog = false }) { Text(strings.close) } }
        )
    }
}

@Composable
private fun SectionLabelRow(title: String, badge: Int, accentColor: Color) {
    val rysal = LocalRysalColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = accentColor
        )
        Surface(
            color = rysal.searchPillBg,
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                text = "$badge",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = rysal.bubbleMeta,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}
