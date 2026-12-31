package com.example

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ArabicStrings
import com.example.core.LocalAppStrings
import com.example.data.local.AppPreferences
import com.example.data.local.CachedConversationEntity
import com.example.data.local.CachedMessageEntity
import com.example.data.local.CachedVoiceFileEntity
import com.example.data.local.PendingOutgoingEntity
import com.example.data.local.RysalDatabase
import com.example.data.model.FriendRequest
import com.example.data.model.OwnerLock
import com.example.data.model.UserProfile
import com.example.data.model.UsernameIndex
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.RysalTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RysalRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: RysalDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RysalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun manifest_and_metadata_match_rysal_security_rules() {
        assertEquals("RYSAL", context.getString(R.string.app_name))
        assertEquals("com.aistudio.rysal.mkrxqp", context.packageName)
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(perms.contains(android.Manifest.permission.INTERNET))
        assertTrue(perms.contains(android.Manifest.permission.RECORD_AUDIO))
        // Ensure zero broad storage permissions
        assertFalse(perms.contains("android.permission.READ_EXTERNAL_STORAGE"))
        assertFalse(perms.contains("android.permission.READ_MEDIA_IMAGES"))
        assertFalse(perms.contains("android.permission.READ_MEDIA_VIDEO"))
    }

    @Test
    fun room_offline_queue_deduplicates_retries_and_persists_messages() = runBlocking {
        val dao = db.cacheDao()

        // 1. Insert pending message offline
        val pending = PendingOutgoingEntity(
            messageId = "msg_uuid_retry_001",
            conversationId = "dm_a_b",
            senderUid = "uid_a",
            senderName = "Alice",
            memberUidsCsv = "uid_a,uid_b",
            text = "رسالة وقت انقطاع الإنترنت",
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
            createdAtMs = 1000L,
            failed = false,
            retryCount = 0
        )
        dao.upsertPending(pending)
        // Re-inserting same UUID (retry) must NOT duplicate
        dao.upsertPending(pending)
        val queued = dao.getAllPendingOutgoing()
        assertEquals(1, queued.size)

        // 2. Mark failure increments retry count
        dao.markPendingFailure("msg_uuid_retry_001", failed = true)
        val afterFail = dao.getAllPendingOutgoing().first()
        assertTrue(afterFail.failed)
        assertEquals(1, afterFail.retryCount)

        // 3. Flush succeeds -> deleted from queue & stored in cached_messages
        dao.deletePending("msg_uuid_retry_001")
        assertTrue(dao.getAllPendingOutgoing().isEmpty())

        dao.upsertMessages(
            listOf(
                CachedMessageEntity(
                    id = "msg_uuid_retry_001",
                    conversationId = "dm_a_b",
                    senderUid = "uid_a",
                    senderName = "Alice",
                    text = "رسالة وقت انقطاع الإنترنت",
                    type = "TEXT",
                    status = "SENT",
                    createdAtMs = 1000L,
                    voiceDurationSec = 0L,
                    attachmentName = "",
                    pendingUpload = false,
                    retryCount = 0
                )
            )
        )
        val cachedMsgs = dao.observeMessages("dm_a_b").first()
        assertEquals(1, cachedMsgs.size)
        assertEquals("msg_uuid_retry_001", cachedMsgs.first().id)

        // 4. Cached conversation ordering (pinned first, then newest)
        dao.upsertConversations(
            listOf(
                CachedConversationEntity("c1", "DIRECT", "Old Pinned", "hi", "TEXT", 100L, pinned = true, archived = false, muted = false),
                CachedConversationEntity("c2", "DIRECT", "New Normal", "yo", "TEXT", 500L, pinned = false, archived = false, muted = false)
            )
        )
        val convs = dao.observeConversations().first()
        assertEquals("c1", convs.first().id)

        // 5. Voice note cache entry round-trip
        dao.upsertVoiceCache(CachedVoiceFileEntity("v1", "/cache/v1.m4a", 15L, 999L))
        assertNotNull(dao.getVoiceCache("v1"))
        assertEquals(15L, dao.getVoiceCache("v1")?.durationSec)
    }

    @Test
    fun settings_hides_owner_panel_for_regular_user() {
        val regularUser = UserProfile(
            uid = "uid_user_1",
            username = "normaluser",
            displayName = "Normal User",
            role = "USER"
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    SettingsScreen(
                        me = regularUser,
                        isVerifiedOwner = false,
                        prefs = AppPreferences(),
                        sessions = emptyList(),
                        activeReleases = emptyList(),
                        currentVersionCode = 1L,
                        onUpdateProfile = { _, _, _, _, onComplete -> onComplete(true) },
                        onUpdatePrivacy = { _, _, _ -> },
                        onChangeTheme = {},
                        onChangeLanguage = {},
                        onRevokeOtherSessions = {},
                        onOpenOwnerPanel = {},
                        onSignOut = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_owner_panel_button").assertDoesNotExist()
        composeRule.onNodeWithText("OWNER", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun settings_shows_owner_panel_for_owner_role() {
        val ownerUser = UserProfile(
            uid = "uid_magdy",
            username = "magdy",
            displayName = "Magdy",
            role = "OWNER"
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    SettingsScreen(
                        me = ownerUser,
                        isVerifiedOwner = true,
                        prefs = AppPreferences(),
                        sessions = emptyList(),
                        activeReleases = emptyList(),
                        currentVersionCode = 1L,
                        onUpdateProfile = { _, _, _, _, onComplete -> onComplete(true) },
                        onUpdatePrivacy = { _, _, _ -> },
                        onChangeTheme = {},
                        onChangeLanguage = {},
                        onRevokeOtherSessions = {},
                        onOpenOwnerPanel = {},
                        onSignOut = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_owner_panel_button").assertIsDisplayed()
    }

    @Test
    fun onboarding_hides_all_owner_and_admin_options_even_for_first_user() {
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    OnboardingScreen(
                        email = "magdyelhaag2@gmail.com",
                        defaultDisplayName = "Magdy",
                        emailVerified = true,
                        ownerLock = null,
                        busy = false,
                        errorText = null,
                        onSubmit = { _, _, _ -> },
                        onSignOut = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("إكمال ملفك في RYSAL").assertIsDisplayed()
        composeRule.onNodeWithText("OWNER", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("ADMIN", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("المالك", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("لوحة المدير", substring = true).assertDoesNotExist()
    }

    @Test
    fun onboarding_blocks_stranger_before_owner_bootstrap() {
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    OnboardingScreen(
                        email = "stranger@example.com",
                        defaultDisplayName = "Stranger",
                        emailVerified = true,
                        ownerLock = null,
                        busy = false,
                        errorText = null,
                        onSubmit = { _, _, _ -> },
                        onSignOut = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("التسجيل العام مغلق حاليًا").assertIsDisplayed()
        composeRule.onNodeWithText("OWNER", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("الإدارة", substring = true).assertDoesNotExist()
    }

    @Test
    fun onboarding_blocks_registration_when_closed_by_owner() {
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    OnboardingScreen(
                        email = "late@example.com",
                        defaultDisplayName = "Late",
                        emailVerified = true,
                        ownerLock = OwnerLock(ownerUid = "uid_magdy", ownerUsername = "magdy", registrationOpen = false),
                        busy = false,
                        errorText = null,
                        onSubmit = { _, _, _ -> },
                        onSignOut = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("التسجيل العام مغلق حاليًا").assertIsDisplayed()
        composeRule.onNodeWithText("OWNER", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("الإدارة", substring = true).assertDoesNotExist()
    }

    @Test
    fun contacts_and_chats_empty_states_render_exact_search_controls() {
        val me = UserProfile(uid = "uid_magdy", username = "magdy", displayName = "Magdy", role = "OWNER")
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    ContactsScreen(
                        me = me,
                        contacts = emptyList(),
                        requests = emptyList(),
                        searchLoading = false,
                        searchResult = null,
                        searchMessage = null,
                        onSearchExact = {},
                        onSendRequest = {},
                        onRespondRequest = { _, _ -> },
                        onOpenChat = {},
                        onToggleBlock = {},
                        onUnfriend = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exact_username_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("exact_username_search_button").assertIsDisplayed()
    }

    @Test
    fun contacts_shows_add_button_for_searched_new_user() {
        val me = UserProfile(uid = "uid_alice", username = "alice", displayName = "Alice", role = "USER")
        val target = UsernameIndex(uid = "uid_bob", username = "bob", displayName = "Bob", bio = "Hi")
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    ContactsScreen(
                        me = me,
                        contacts = emptyList(),
                        requests = emptyList(),
                        searchLoading = false,
                        searchResult = target,
                        searchMessage = null,
                        onSearchExact = {},
                        onSendRequest = {},
                        onRespondRequest = { _, _ -> },
                        onOpenChat = {},
                        onToggleBlock = {},
                        onUnfriend = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("send_friend_request_button").assertIsDisplayed()
        composeRule.onNodeWithText("إضافة").assertIsDisplayed()
    }

    @Test
    fun contacts_shows_accept_button_when_searched_user_sent_incoming_request() {
        val me = UserProfile(uid = "uid_alice", username = "alice", displayName = "Alice", role = "USER")
        val target = UsernameIndex(uid = "uid_bob", username = "bob", displayName = "Bob", bio = "Hi")
        val incomingReq = FriendRequest(
            id = "uid_bob_uid_alice",
            fromUid = "uid_bob",
            toUid = "uid_alice",
            fromUsername = "bob",
            fromDisplayName = "Bob",
            toUsername = "alice",
            toDisplayName = "Alice",
            status = "PENDING",
            memberUids = listOf("uid_bob", "uid_alice")
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme {
                    ContactsScreen(
                        me = me,
                        contacts = emptyList(),
                        requests = listOf(incomingReq),
                        searchLoading = false,
                        searchResult = target,
                        searchMessage = null,
                        onSearchExact = {},
                        onSendRequest = {},
                        onRespondRequest = { _, _ -> },
                        onOpenChat = {},
                        onToggleBlock = {},
                        onUnfriend = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("accept_searched_request_button").assertIsDisplayed()
        composeRule.onNodeWithTag("send_friend_request_button").assertDoesNotExist()
    }

    @Test
    fun google_sign_in_default_web_client_id_is_generated_from_google_services() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val projectId = ctx.getString(R.string.project_id)
        val clientId = ctx.getString(R.string.default_web_client_id)
        assertEquals("gen-lang-client-0704448319", projectId)
        assertEquals("com.aistudio.rysal.mkrxqp", ctx.packageName)
        assertTrue(clientId.endsWith(".apps.googleusercontent.com"))
        assertTrue(clientId.startsWith("191118729947-"))
    }
}
