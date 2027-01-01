package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ArabicStrings
import com.example.core.LocalAppStrings
import com.example.data.local.MessageReminderEntity
import com.example.data.local.RysalDatabase
import com.example.data.local.ThemeMode
import com.example.data.model.ChatCustomization
import com.example.data.model.ChatLastReadMarker
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSearchDateFilter
import com.example.data.model.ChatSearchFilter
import com.example.data.model.ChatSearchTypeFilter
import com.example.data.model.ContrastGuard
import com.example.data.model.LastReadDividerHelper
import com.example.data.model.LinkPreviewHelper
import com.example.data.model.MessageType
import com.example.data.model.RysalTouchPresets
import com.example.data.model.filterMessagesAdvanced
import com.example.data.reminders.MessageReminderManager
import com.example.ui.components.ChatCustomizationDialog
import com.example.ui.components.MessageOfTheDayBanner
import com.example.ui.components.RysalAdvancedSearchBar
import com.example.ui.components.SafeLinkPreviewCard
import com.example.ui.components.UnreadDividerPill
import com.example.ui.theme.IvoryBg
import com.example.ui.theme.IvoryBubbleIncoming
import com.example.ui.theme.IvoryBubbleOutgoing
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBubbleIncoming
import com.example.ui.theme.ObsidianBubbleOutgoing
import com.example.ui.theme.RysalSagePrimaryDark
import com.example.ui.theme.RysalSagePrimaryLight
import com.example.ui.theme.RysalTheme
import com.example.ui.theme.TextPrimaryDark
import com.example.ui.theme.TextPrimaryLight
import com.example.ui.theme.TextSecondaryDark
import com.example.ui.theme.TextSecondaryLight
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RysalPhase4TouchTest {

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
    fun eye_comfort_palette_and_all_bubble_presets_meet_wcag_aa_contrast() {
        // Light mode core pairs
        assertTrue(ContrastGuard.isReadable(TextPrimaryLight, IvoryBg))
        assertTrue(ContrastGuard.isReadable(TextSecondaryLight, IvoryBg))
        assertTrue(ContrastGuard.isReadable(TextPrimaryLight, IvoryBubbleOutgoing))
        assertTrue(ContrastGuard.isReadable(TextPrimaryLight, IvoryBubbleIncoming))
        assertTrue(ContrastGuard.isReadable(RysalSagePrimaryLight, IvoryBg))

        // Dark mode core pairs
        assertTrue(ContrastGuard.isReadable(TextPrimaryDark, ObsidianBg))
        assertTrue(ContrastGuard.isReadable(TextSecondaryDark, ObsidianBg))
        assertTrue(ContrastGuard.isReadable(TextPrimaryDark, ObsidianBubbleOutgoing))
        assertTrue(ContrastGuard.isReadable(TextPrimaryDark, ObsidianBubbleIncoming))
        assertTrue(ContrastGuard.isReadable(RysalSagePrimaryDark, ObsidianBg))

        // All 6 wallpapers and 6 custom bubble presets
        assertEquals(6, RysalTouchPresets.wallpapers.size)
        assertEquals(6, RysalTouchPresets.bubbles.size)

        RysalTouchPresets.bubbles.forEach { preset ->
            assertTrue(
                "Preset ${preset.id} failed Light contrast (>= 4.5)",
                preset.isAccessible(isDark = false)
            )
            assertTrue(
                "Preset ${preset.id} failed Dark contrast (>= 4.5)",
                preset.isAccessible(isDark = true)
            )
        }
    }

    @Test
    fun chat_customization_codec_roundtrips_and_guards_invalid_ids() {
        val custom = ChatCustomization(wallpaperId = "sage_mist", bubbleId = "eucalyptus")
        val decoded = ChatCustomization.decode(custom.encode())
        assertEquals("sage_mist", decoded.wallpaperId)
        assertEquals("eucalyptus", decoded.bubbleId)
        assertFalse(decoded.isDefault)

        val fallback = ChatCustomization.decode("nonexistent_wp|bad_bubble")
        assertTrue(fallback.isDefault)
        assertEquals(RysalTouchPresets.DEFAULT_WALLPAPER_ID, fallback.wallpaperId)
        assertEquals(RysalTouchPresets.DEFAULT_BUBBLE_ID, fallback.bubbleId)
    }

    @Test
    fun last_read_divider_identifies_exact_first_unread_message_without_duplication() {
        val now = System.currentTimeMillis()
        val msgs = listOf(
            ChatMessage(id = "m1", senderUid = "peer", text = "old", createdAt = Timestamp(Date(now - 5000))),
            ChatMessage(id = "m2", senderUid = "me", text = "my reply", createdAt = Timestamp(Date(now - 4000))),
            ChatMessage(id = "m3", senderUid = "system", type = MessageType.SYSTEM.name, text = "sys", createdAt = Timestamp(Date(now - 3000))),
            ChatMessage(id = "m4", senderUid = "peer", deletedForAll = true, text = "", createdAt = Timestamp(Date(now - 2000))),
            ChatMessage(id = "m5", senderUid = "peer", text = "new unread 1", createdAt = Timestamp(Date(now - 1000))),
            ChatMessage(id = "m6", senderUid = "peer", text = "new unread 2", createdAt = Timestamp(Date(now)))
        )

        val marker = ChatLastReadMarker(messageId = "m1", lastReadAtMs = now - 5000)
        val dividerId = LastReadDividerHelper.firstUnreadMessageId(msgs, marker, currentUid = "me")
        assertEquals("m5", dividerId)

        // When caught up to m6, no divider should show
        val caughtUp = ChatLastReadMarker(messageId = "m6", lastReadAtMs = now)
        assertNull(LastReadDividerHelper.firstUnreadMessageId(msgs, caughtUp, currentUid = "me"))
    }

    @Test
    fun link_preview_helper_parses_domain_and_safety_locally_without_network() {
        val safe = LinkPreviewHelper.firstPreview("اقرأ الدليل في https://developer.android.com/compose?hl=ar")
        assertNotNull(safe)
        assertEquals("developer.android.com", safe!!.domain)
        assertEquals("https", safe.scheme)
        assertTrue(safe.isHttps)
        assertFalse(safe.isSuspicious)

        val httpUrl = LinkPreviewHelper.firstPreview("Check http://192.168.1.50/login.php")
        assertNotNull(httpUrl)
        assertFalse(httpUrl!!.isHttps)
        assertTrue(httpUrl.isSuspicious)
    }

    @Test
    fun advanced_search_filters_by_text_media_type_starred_date_and_sender() {
        val now = System.currentTimeMillis()
        val oldMs = now - TimeUnit.DAYS.toMillis(45)
        val weekMs = now - TimeUnit.DAYS.toMillis(3)
        val msgs = listOf(
            ChatMessage(id = "t1", senderUid = "u1", senderName = "Ali", text = "Hello RYSAL", type = MessageType.TEXT.name, createdAt = Timestamp(Date(now - 1000))),
            ChatMessage(id = "i1", senderUid = "u2", senderName = "Omar", text = "photo caption", type = MessageType.IMAGE.name, createdAt = Timestamp(Date(weekMs))),
            ChatMessage(id = "v1", senderUid = "u1", senderName = "Ali", text = "trip.mp4", type = MessageType.VIDEO.name, attachmentName = "trip.mp4", createdAt = Timestamp(Date(weekMs))),
            ChatMessage(id = "f1", senderUid = "u2", senderName = "Omar", text = "spec.pdf", type = MessageType.FILE.name, attachmentName = "spec.pdf", starredBy = mapOf("me" to true), createdAt = Timestamp(Date(oldMs))),
            ChatMessage(id = "a1", senderUid = "u1", senderName = "Ali", text = "", type = MessageType.VOICE.name, createdAt = Timestamp(Date(now - 2000))),
            ChatMessage(id = "d1", senderUid = "u1", senderName = "Ali", text = "deleted", deletedForAll = true, createdAt = Timestamp(Date(now)))
        )

        assertEquals(listOf("t1"), filterMessagesAdvanced(msgs, ChatSearchFilter(query = "rysal"), "me", now).map { it.id })
        assertEquals(listOf("i1"), filterMessagesAdvanced(msgs, ChatSearchFilter(type = ChatSearchTypeFilter.IMAGE), "me", now).map { it.id })
        assertEquals(listOf("v1"), filterMessagesAdvanced(msgs, ChatSearchFilter(type = ChatSearchTypeFilter.VIDEO), "me", now).map { it.id })
        assertEquals(listOf("f1"), filterMessagesAdvanced(msgs, ChatSearchFilter(type = ChatSearchTypeFilter.FILE), "me", now).map { it.id })
        assertEquals(listOf("a1"), filterMessagesAdvanced(msgs, ChatSearchFilter(type = ChatSearchTypeFilter.VOICE), "me", now).map { it.id })
        assertEquals(listOf("f1"), filterMessagesAdvanced(msgs, ChatSearchFilter(type = ChatSearchTypeFilter.STARRED), "me", now).map { it.id })
        assertEquals(listOf("t1", "a1"), filterMessagesAdvanced(msgs, ChatSearchFilter(date = ChatSearchDateFilter.TODAY), "me", now).map { it.id })
        assertEquals(listOf("t1", "i1", "v1", "a1"), filterMessagesAdvanced(msgs, ChatSearchFilter(date = ChatSearchDateFilter.LAST_7_DAYS), "me", now).map { it.id })
        assertEquals(listOf("i1", "f1"), filterMessagesAdvanced(msgs, ChatSearchFilter(senderUid = "u2"), "me", now).map { it.id })
    }

    @Test
    fun room_message_reminders_crud_and_manager_scheduling_work() = runBlocking {
        val dao = db.cacheDao()
        val futureMs = System.currentTimeMillis() + 3_600_000L
        val entity = MessageReminderEntity(
            id = "rem_1",
            conversationId = "conv_1",
            conversationTitle = "أحمد",
            messageId = "msg_99",
            messageSnippet = "مراجعة الملف قبل الاجتماع",
            note = "تذكير مهم",
            triggerAtMs = futureMs
        )
        dao.upsertReminder(entity)

        val active = dao.observeActiveReminders().first()
        assertEquals(1, active.size)
        assertEquals("msg_99", active.first().messageId)

        val scheduled = MessageReminderManager.scheduleReminder(context, entity)
        assertTrue(scheduled)

        dao.markReminderFired("rem_1")
        assertTrue(dao.observeActiveReminders().first().isEmpty())

        dao.deleteReminder("rem_1")
        assertNull(dao.getReminder("rem_1"))
    }

    @Test
    fun phase4_compose_components_render_correctly_in_calm_theme() {
        val preview = LinkPreviewHelper.parseSafePreview("https://rysal.app/guide")

        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme(themeMode = ThemeMode.WARM_LIGHT, reduceMotion = false) {
                    androidx.compose.foundation.layout.Column {
                        UnreadDividerPill()
                        MessageOfTheDayBanner(
                            text = "نرحب بالجميع في محادثة المشروع",
                            authorName = "مجدي",
                            canEdit = true,
                            onEditClick = {}
                        )
                        SafeLinkPreviewCard(preview = preview)
                        RysalAdvancedSearchBar(
                            filter = ChatSearchFilter(query = "رسالة"),
                            matchCount = 3,
                            onFilterChange = {},
                            onClose = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("نرحب بالجميع في محادثة المشروع").assertIsDisplayed()
        composeRule.onNodeWithText("rysal.app").assertIsDisplayed()
        composeRule.onNodeWithTag("advanced_search_bar").assertIsDisplayed()
    }

    @Test
    fun chat_customization_dialog_saves_and_resets_defaults() {
        var savedCustom: ChatCustomization? = null
        var resetCalled = false

        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides ArabicStrings) {
                RysalTheme(themeMode = ThemeMode.WARM_LIGHT, reduceMotion = true) {
                    ChatCustomizationDialog(
                        currentCustomization = ChatCustomization(),
                        onDismiss = {},
                        onSave = { savedCustom = it },
                        onResetDefault = { resetCalled = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("wp_sage_mist")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("bb_eucalyptus")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("save_customization_button").performClick()
        composeRule.waitForIdle()
        assertEquals(ChatCustomization("sage_mist", "eucalyptus"), savedCustom)

        composeRule.onNodeWithTag("reset_default_customization_button").performClick()
        composeRule.waitForIdle()
        assertTrue(resetCalled)
    }
}
