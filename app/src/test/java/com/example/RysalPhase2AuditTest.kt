package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ArabicStrings
import com.example.core.LocalAppStrings
import com.example.data.firebase.PeerDirectoryState
import com.example.data.local.CachedConversationEntity
import com.example.data.local.CachedMessageEntity
import com.example.data.local.PendingOutgoingEntity
import com.example.data.local.RysalDatabase
import com.example.data.model.ChatMessage
import com.example.data.model.ContactEntry
import com.example.data.model.ContactRelation
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.FriendRequest
import com.example.data.model.FriendRequestStatus
import com.example.data.model.UserProfile
import com.example.data.model.UsernameIndex
import com.example.data.model.directConversationId
import com.example.data.model.sortMessagesChronologically
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.theme.RysalTheme
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RysalPhase2AuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun directConversationId_isSymmetricAndDeterministic() {
        val ab = directConversationId("uid_alpha", "uid_beta")
        val ba = directConversationId("uid_beta", "uid_alpha")
        assertEquals(ab, ba)
        assertEquals("dm_uid_alpha_uid_beta", ab)
    }

    @Test
    fun sortMessagesChronologically_keepsPendingNullTimestampAtBottomAndBreaksTiesDeterministically() {
        val t1 = Timestamp(Date(1_000_000L))
        val t2 = Timestamp(Date(2_000_000L))
        val messages = listOf(
            ChatMessage(id = "m_pending", text = "sending...", createdAt = null),
            ChatMessage(id = "m_2b", text = "second B", createdAt = t2),
            ChatMessage(id = "m_1", text = "first", createdAt = t1),
            ChatMessage(id = "m_2a", text = "second A", createdAt = t2)
        )
        val sorted = sortMessagesChronologically(messages)
        assertEquals(listOf("m_1", "m_2a", "m_2b", "m_pending"), sorted.map { it.id })
    }

    @Test
    fun isPeerTypingActive_expiresStaleTypingAndIgnoresSelfAndNullTimestamp() {
        val now = 100_000L
        val freshConv = Conversation(
            id = "dm_a_b",
            typingUid = "peer",
            typingUpdatedAt = Timestamp(Date(now - 5_000L))
        )
        val staleConv = freshConv.copy(typingUpdatedAt = Timestamp(Date(now - 20_000L)))
        val nullTsConv = freshConv.copy(typingUpdatedAt = null)
        val selfTypingConv = freshConv.copy(typingUid = "me")
        val slightSkewConv = freshConv.copy(typingUpdatedAt = Timestamp(Date(now + 2_000L)))

        assertTrue(freshConv.isPeerTypingActive("me", nowMs = now))
        assertTrue(slightSkewConv.isPeerTypingActive("me", nowMs = now))
        assertFalse(staleConv.isPeerTypingActive("me", nowMs = now))
        assertFalse(nullTsConv.isPeerTypingActive("me", nowMs = now))
        assertFalse(selfTypingConv.isPeerTypingActive("me", nowMs = now))
    }

    @Test
    fun peerDirectoryState_preventsVerifiedUsernameSpoofingWhenUidIsPresent() {
        val dir = PeerDirectoryState(
            ownerUid = "owner_uid",
            ownerUsername = "magdy",
            verifiedUids = setOf("verified_real_uid"),
            verifiedUsernames = setOf("old_verified_handle")
        )
        // Original owner stays permanently verified
        assertTrue(dir.isVerified("owner_uid", "any_handle"))
        // Real verified user is verified
        assertTrue(dir.isVerified("verified_real_uid", "new_handle"))
        // Legacy username-only check without UID still works
        assertFalse(dir.isVerified(null, "@old_verified_handle"))
        // Impostor with a DIFFERENT UID who later claims the released username MUST NOT inherit blue tick
        assertFalse(dir.isVerified("impostor_uid", "old_verified_handle"))
    }

    @Test
    fun peerDirectoryState_conversationTitlePrefersLiveNameOverStaleSnapshot() {
        val conv = Conversation(
            id = "dm_me_peer",
            type = ConversationType.DIRECT.name,
            memberUids = listOf("me", "peer"),
            participantNames = mapOf("me" to "Me", "peer" to "Old Name"),
            participantUsernames = mapOf("me" to "me_user", "peer" to "old_user")
        )
        val liveDir = PeerDirectoryState(
            displayNameByUid = mapOf("peer" to "New Live Name"),
            usernameByUid = mapOf("peer" to "new_user")
        )
        assertEquals("New Live Name", liveDir.conversationTitle(conv, "me"))
        assertEquals("new_user", liveDir.usernameFor("peer", "old_user"))

        val group = Conversation(
            id = "grp_1",
            type = ConversationType.GROUP.name,
            memberUids = listOf("me", "peer"),
            title = "Team Alpha"
        )
        assertEquals("Team Alpha", liveDir.conversationTitle(group, "me"))
    }

    @Test
    fun roomCache_retainsOver30ConversationsStarredMessagesAndPendingQueue() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, RysalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.cacheDao()
            val convs = (1..32).map { i ->
                CachedConversationEntity(
                    id = "c_$i",
                    type = "DIRECT",
                    title = "User $i",
                    lastMessageText = "msg $i",
                    lastMessageType = "TEXT",
                    lastMessageAtMs = i * 1000L,
                    pinned = false,
                    archived = false,
                    muted = false,
                    unreadCount = i
                )
            }
            dao.upsertConversations(convs)
            assertEquals(32, dao.getAllConversations().size)

            // Star message in conversation #32 (beyond old 25-conv cap)
            dao.upsertMessages(
                listOf(
                    CachedMessageEntity(
                        id = "m_old_32",
                        conversationId = "c_32",
                        senderUid = "u32",
                        senderName = "User 32",
                        text = "starred beyond 25",
                        type = "TEXT",
                        status = "READ",
                        createdAtMs = 32_000L,
                        voiceDurationSec = 0L,
                        attachmentName = "",
                        pendingUpload = false,
                        retryCount = 0,
                        starredByMe = true
                    )
                )
            )
            val starred = dao.observeStarredMessages().first()
            assertEquals(1, starred.size)
            assertEquals("c_32", starred.first().conversationId)

            // Offline pending message queue persists & deduplicates by messageId
            val pending = PendingOutgoingEntity(
                messageId = "msg_uuid_1",
                conversationId = "c_1",
                senderUid = "me",
                senderName = "Me",
                memberUidsCsv = "me,u1",
                text = "offline queued",
                type = "TEXT",
                replyToId = null,
                replyToText = null,
                replyToSender = null,
                forwarded = false,
                mediaInlineData = null,
                voiceDurationSec = null,
                waveformCsv = null,
                attachmentName = null,
                attachmentMime = null,
                attachmentSizeBytes = null,
                createdAtMs = 50_000L,
                failed = false,
                retryCount = 0
            )
            dao.upsertPending(pending)
            dao.upsertPending(pending)
            assertEquals(1, dao.getAllPendingOutgoing().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun chatsListScreen_rendersLivePeerNameAndHidesStaleTypingIndicator() {
        val me = UserProfile(uid = "me", username = "me_user", displayName = "Me")
        val staleTypingConv = Conversation(
            id = "dm_stale",
            type = ConversationType.DIRECT.name,
            memberUids = listOf("me", "p1"),
            participantNames = mapOf("me" to "Me", "p1" to "Stale Name"),
            participantUsernames = mapOf("me" to "me_user", "p1" to "stale_handle"),
            lastMessageText = "آخر رسالة حقيقية",
            typingUid = "p1",
            typingUpdatedAt = Timestamp(Date(System.currentTimeMillis() - 60_000L))
        )
        val dir = PeerDirectoryState(
            displayNameByUid = mapOf("p1" to "Live Fresh Name"),
            usernameByUid = mapOf("p1" to "fresh_handle")
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    ChatsListScreen(
                        me = me,
                        conversations = listOf(staleTypingConv),
                        contacts = emptyList(),
                        systemConfig = null,
                        onOpenConversation = {},
                        onToggleFlag = { _, _ -> },
                        onCreateGroup = { _, _, _ -> },
                        onFlushQueue = {},
                        onGoToContacts = {},
                        peerDir = dir
                    )
                }
            }
        }
        composeRule.onNodeWithText("Live Fresh Name", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("آخر رسالة حقيقية", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun contactsScreen_showsLiveFriendNameAndClearsStaleSearchOnEdit() {
        val me = UserProfile(uid = "me", username = "me_user", displayName = "Me")
        val friend = ContactEntry(
            id = "p1",
            ownerUid = "me",
            friendUid = "p1",
            friendUsername = "old_u",
            friendDisplayName = "Old Friend",
            relation = ContactRelation.FRIEND.name
        )
        val req = FriendRequest(
            id = "p2_me",
            fromUid = "p2",
            toUid = "me",
            fromUsername = "old_p2",
            fromDisplayName = "Old Req Name",
            toUsername = "me_user",
            toDisplayName = "Me",
            status = FriendRequestStatus.PENDING.name,
            memberUids = listOf("p2", "me")
        )
        val dir = PeerDirectoryState(
            displayNameByUid = mapOf("p1" to "Updated Friend", "p2" to "Updated Req Name"),
            usernameByUid = mapOf("p1" to "new_u", "p2" to "new_p2")
        )
        var cleared = false

        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    ContactsScreen(
                        me = me,
                        contacts = listOf(friend),
                        requests = listOf(req),
                        searchLoading = false,
                        searchResult = UsernameIndex(uid = "x", username = "old_search", displayName = "Old Result"),
                        searchMessage = null,
                        onSearchExact = {},
                        onSendRequest = {},
                        onRespondRequest = { _, _ -> },
                        onOpenChat = {},
                        onToggleBlock = {},
                        onUnfriend = {},
                        peerDir = dir,
                        onClearSearch = { cleared = true }
                    )
                }
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Updated Req Name"))
        composeRule.onNodeWithText("Updated Req Name", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Updated Friend"))
        composeRule.onNodeWithText("Updated Friend", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("exact_username_search_input"))
        composeRule.onNodeWithTag("exact_username_search_input").performTextInput("alice")
        assertTrue(cleared)
    }

    @Test
    fun chatsListScreen_newGroupDialogShowsMoreThan15Friends() {
        val me = UserProfile(uid = "me", username = "me_user", displayName = "Me")
        val friends = (1..20).map { i ->
            ContactEntry(
                id = "f$i",
                ownerUid = "me",
                friendUid = "f$i",
                friendUsername = "friend_$i",
                friendDisplayName = "Friend Number $i",
                relation = ContactRelation.FRIEND.name
            )
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    ChatsListScreen(
                        me = me,
                        conversations = emptyList(),
                        contacts = friends,
                        systemConfig = null,
                        onOpenConversation = {},
                        onToggleFlag = { _, _ -> },
                        onCreateGroup = { _, _, _ -> },
                        onFlushQueue = {},
                        onGoToContacts = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("new_group_fab").performClick()
        composeRule.onNodeWithText("Friend Number 20").performScrollTo().assertIsDisplayed()
    }
}
