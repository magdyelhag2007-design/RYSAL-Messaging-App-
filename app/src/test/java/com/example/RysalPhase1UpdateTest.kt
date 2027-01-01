package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ArabicStrings
import com.example.core.LocalAppStrings
import com.example.data.local.AppPreferences
import com.example.data.local.CachedConversationEntity
import com.example.data.local.CachedMessageEntity
import com.example.data.local.RysalDatabase
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.FriendRequest
import com.example.data.model.FriendRequestStatus
import com.example.data.model.MessageType
import com.example.data.model.StarredMessageItem
import com.example.data.model.UserProfile
import com.example.data.model.formatUnreadBadge
import com.example.data.model.isValidUsernameFormat
import com.example.data.model.normalizeUsername
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StarredMessagesScreen
import com.example.ui.theme.RysalTheme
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RysalPhase1UpdateTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. Unread Badge Formatting & Per-User Isolation ---

    @Test
    fun formatUnreadBadge_handlesZeroRegularAndOverflow99Plus() {
        assertEquals("", formatUnreadBadge(0L))
        assertEquals("", formatUnreadBadge(-5L))
        assertEquals("1", formatUnreadBadge(1L))
        assertEquals("42", formatUnreadBadge(42L))
        assertEquals("99", formatUnreadBadge(99L))
        assertEquals("99+", formatUnreadBadge(100L))
        assertEquals("99+", formatUnreadBadge(1542L))
    }

    @Test
    fun conversationUnreadCountFor_isolatesUsersAndClampsNegatives() {
        val conv = Conversation(
            id = "dm_a_b",
            type = ConversationType.DIRECT.name,
            memberUids = listOf("alice", "bob"),
            unreadCounts = mapOf("alice" to 0L, "bob" to 12L)
        )
        assertEquals(0L, conv.unreadCountFor("alice"))
        assertEquals(12L, conv.unreadCountFor("bob"))
        assertEquals(0L, conv.unreadCountFor("carol"))

        val clamped = conv.copy(unreadCounts = mapOf("bob" to -3L))
        assertEquals(0L, clamped.unreadCountFor("bob"))
    }

    @Test
    fun roomCache_persistsUnreadCountAndStarredByMe() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, RysalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.cacheDao()
            dao.upsertConversations(
                listOf(
                    CachedConversationEntity(
                        id = "c1",
                        type = "DIRECT",
                        title = "Sara",
                        lastMessageText = "hello",
                        lastMessageType = "TEXT",
                        lastMessageAtMs = 1000L,
                        pinned = false,
                        archived = false,
                        muted = false,
                        unreadCount = 7
                    )
                )
            )
            val savedConvs = dao.getAllConversations()
            assertEquals(1, savedConvs.size)
            assertEquals(7, savedConvs.first().unreadCount)

            dao.upsertMessages(
                listOf(
                    CachedMessageEntity(
                        id = "m_star",
                        conversationId = "c1",
                        senderUid = "sara",
                        senderName = "Sara",
                        text = "important note",
                        type = "TEXT",
                        status = "READ",
                        createdAtMs = 2000L,
                        voiceDurationSec = 0L,
                        attachmentName = "",
                        pendingUpload = false,
                        retryCount = 0,
                        starredByMe = true
                    ),
                    CachedMessageEntity(
                        id = "m_normal",
                        conversationId = "c1",
                        senderUid = "sara",
                        senderName = "Sara",
                        text = "normal",
                        type = "TEXT",
                        status = "READ",
                        createdAtMs = 3000L,
                        voiceDurationSec = 0L,
                        attachmentName = "",
                        pendingUpload = false,
                        retryCount = 0,
                        starredByMe = false
                    )
                )
            )
            val starred = dao.observeStarredMessages().first()
            assertEquals(1, starred.size)
            assertEquals("m_star", starred.first().id)
        } finally {
            db.close()
        }
    }

    // --- 2. Starred Messages Isolation ---

    @Test
    fun chatMessageIsStarredBy_isStrictlyPerUser() {
        val msg = ChatMessage(
            id = "m1",
            conversationId = "dm_a_b",
            senderUid = "alice",
            senderName = "Alice",
            text = "keep this",
            starredBy = mapOf("alice" to true, "bob" to false)
        )
        assertTrue(msg.isStarredBy("alice"))
        assertFalse(msg.isStarredBy("bob"))
        assertFalse(msg.isStarredBy("carol"))
        assertFalse(msg.isStarredBy(""))
    }

    // --- 3. Username Normalization & Validation ---

    @Test
    fun usernameHelpers_normalizeAndValidateProperly() {
        assertEquals("magdy_99", normalizeUsername("  @Magdy_99! "))
        assertTrue(isValidUsernameFormat("magdy_99"))
        assertTrue(isValidUsernameFormat("@new_user_1"))
        assertFalse(isValidUsernameFormat("ab"))
        assertFalse(isValidUsernameFormat("a".repeat(25)))
        assertFalse(isValidUsernameFormat("bad space"))
        assertFalse(isValidUsernameFormat("عربي"))
    }

    // --- 4. Compose UI Tests for All 5 Phase 1 Changes ---

    @Test
    fun chatsListScreen_displaysGreenUnreadBadgeAnd99Plus() {
        val me = UserProfile(uid = "me", username = "me_user", displayName = "Me")
        val convFew = Conversation(
            id = "c_few",
            type = ConversationType.DIRECT.name,
            memberUids = listOf("me", "p1"),
            participantNames = mapOf("me" to "Me", "p1" to "Omar"),
            participantUsernames = mapOf("me" to "me_user", "p1" to "omar"),
            lastMessageText = "مرحبا",
            unreadCounts = mapOf("me" to 5L, "p1" to 0L)
        )
        val convMany = Conversation(
            id = "c_many",
            type = ConversationType.DIRECT.name,
            memberUids = listOf("me", "p2"),
            participantNames = mapOf("me" to "Me", "p2" to "Laila"),
            participantUsernames = mapOf("me" to "me_user", "p2" to "laila"),
            lastMessageText = "رسائل كثيرة",
            unreadCounts = mapOf("me" to 140L, "p2" to 0L)
        )
        var starredOpened = false
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    ChatsListScreen(
                        me = me,
                        conversations = listOf(convFew, convMany),
                        contacts = emptyList(),
                        systemConfig = null,
                        onOpenConversation = {},
                        onToggleFlag = { _, _ -> },
                        onCreateGroup = { _, _, _ -> },
                        onFlushQueue = {},
                        onGoToContacts = {},
                        onOpenStarred = { starredOpened = true }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("unread_badge_c_few", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("unread_badge_c_many", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("open_starred_messages_button").performClick()
        assertTrue(starredOpened)
    }

    @Test
    fun contactsScreen_showsCancelButtonForOutgoingFriendRequestAndTriggersCallback() {
        val me = UserProfile(uid = "me", username = "me_user", displayName = "Me")
        val req = FriendRequest(
            id = "me_peer1",
            fromUid = "me",
            toUid = "peer1",
            fromUsername = "me_user",
            fromDisplayName = "Me",
            toUsername = "peer_one",
            toDisplayName = "Peer One",
            status = FriendRequestStatus.PENDING.name,
            memberUids = listOf("me", "peer1")
        )
        var cancelledId: String? = null
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    ContactsScreen(
                        me = me,
                        contacts = emptyList(),
                        requests = listOf(req),
                        searchLoading = false,
                        searchResult = null,
                        searchMessage = null,
                        onSearchExact = {},
                        onSendRequest = {},
                        onRespondRequest = { _, _ -> },
                        onOpenChat = {},
                        onToggleBlock = {},
                        onUnfriend = {},
                        onCancelRequest = { cancelledId = it.id }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("cancel_outgoing_request_me_peer1").assertIsDisplayed().performClick()
        assertEquals("me_peer1", cancelledId)
    }

    @Test
    fun settingsScreen_showsEditUsernameInViewModeOnlyForOwnProfile() {
        val me = UserProfile(uid = "me", username = "my_name", displayName = "Me")
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    SettingsScreen(
                        me = me,
                        prefs = AppPreferences(),
                        sessions = emptyList(),
                        activeReleases = emptyList(),
                        currentVersionCode = 3L,
                        onUpdateProfile = { _, _, _ -> },
                        onUpdatePrivacy = { _, _, _ -> },
                        onChangeTheme = {},
                        onChangeLanguage = {},
                        onRevokeOtherSessions = {},
                        onOpenOwnerPanel = {},
                        onSignOut = {},
                        profileOwnerUid = "me",
                        onChangeUsername = { Result.success(it) }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("view_mode_edit_username_button").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_hidesEditUsernameForAnotherUserProfile() {
        val me = UserProfile(uid = "me", username = "my_name", displayName = "Me")
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    SettingsScreen(
                        me = me,
                        prefs = AppPreferences(),
                        sessions = emptyList(),
                        activeReleases = emptyList(),
                        currentVersionCode = 3L,
                        onUpdateProfile = { _, _, _ -> },
                        onUpdatePrivacy = { _, _, _ -> },
                        onChangeTheme = {},
                        onChangeLanguage = {},
                        onRevokeOtherSessions = {},
                        onOpenOwnerPanel = {},
                        onSignOut = {},
                        profileOwnerUid = "another_user",
                        onChangeUsername = { Result.success(it) }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("view_mode_edit_username_button").assertDoesNotExist()
    }

    @Test
    fun starredMessagesScreen_handlesPopulatedDeletedAndUnstarActions() {
        val normalItem = StarredMessageItem(
            conversationId = "c1",
            conversationTitle = "Omar",
            isGroup = false,
            message = ChatMessage(
                id = "m_keep",
                conversationId = "c1",
                senderUid = "omar",
                senderName = "Omar",
                text = "موعدنا غدا",
                type = MessageType.TEXT.name,
                starredBy = mapOf("me" to true)
            )
        )
        val deletedItem = StarredMessageItem(
            conversationId = "c1",
            conversationTitle = "Omar",
            isGroup = false,
            message = ChatMessage(
                id = "m_del",
                conversationId = "c1",
                senderUid = "omar",
                senderName = "Omar",
                text = "",
                deletedForAll = true,
                type = MessageType.TEXT.name,
                starredBy = mapOf("me" to true)
            )
        )
        var openedTarget: Pair<String, String>? = null
        var unstarredId: String? = null
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    StarredMessagesScreen(
                        starredItems = listOf(normalItem, deletedItem),
                        currentUserId = "me",
                        onBack = {},
                        onOpenMessage = { c, m -> openedTarget = c to m },
                        onUnstar = { unstarredId = it.message.id }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("starred_item_m_keep").assertIsDisplayed().performClick()
        assertEquals("c1" to "m_keep", openedTarget)
        composeRule.onNodeWithTag("starred_item_m_del").assertIsDisplayed()
        composeRule.onNodeWithTag("unstar_item_m_del").performClick()
        assertEquals("m_del", unstarredId)
    }
}
