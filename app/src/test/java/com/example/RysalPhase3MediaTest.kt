package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.core.EnglishStrings
import com.example.core.LocalAppStrings
import com.example.data.firebase.PeerDirectoryState
import com.example.data.media.MediaValidation
import com.example.data.media.StoryPrivacyHelper
import com.example.data.model.ChatMessage
import com.example.data.model.ContactEntry
import com.example.data.model.ContactRelation
import com.example.data.model.MessageType
import com.example.data.model.PrivacyLevel
import com.example.data.model.Story
import com.example.data.model.UserProfile
import com.example.ui.components.MessageBubbleItem
import com.example.ui.screens.StoriesScreen
import com.example.ui.theme.RysalTheme
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RysalPhase3MediaTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- Media Validation ---

    @Test
    fun attachmentValidation_blocksDangerousExtensionsAndDoubleExtensions() {
        listOf("app.apk", "trojan.exe", "script.sh", "payload.js", "invoice.pdf.exe", "update.xapk").forEach { name ->
            val res = MediaValidation.validateAttachment(name, "application/octet-stream", 1024L)
            assertFalse("Expected $name to be blocked", res.allowed)
            assertTrue("Expected $name to be flagged dangerous", res.isDangerous)
            assertNotNull(res.errorAr)
        }
    }

    @Test
    fun attachmentValidation_allowsSafeDocsImagesVideosWithinLimits() {
        val pdf = MediaValidation.validateAttachment("report.pdf", "application/pdf", 250_000L)
        assertTrue(pdf.allowed)
        assertFalse(pdf.isDangerous)
        assertFalse(pdf.isInlineSupported)

        val img = MediaValidation.validateAttachment("photo.jpg", "image/jpeg", 120_000L)
        assertTrue(img.allowed)
        assertTrue(img.isInlineSupported)

        val doc = MediaValidation.validateAttachment("notes.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", 500_000L)
        assertTrue(doc.allowed)
    }

    @Test
    fun attachmentValidation_rejectsOversizedFilesAndUnsupportedExtensions() {
        val huge = MediaValidation.validateAttachment("movie.mp4", "video/mp4", MediaValidation.MAX_DOCUMENT_SIZE_BYTES + 1L)
        assertFalse(huge.allowed)
        assertFalse(huge.isDangerous)

        val badVideo = MediaValidation.validateVideo("clip.mp4", "video/mp4", 1_000_000L, MediaValidation.MAX_VIDEO_DURATION_MS + 5_000L)
        assertFalse(badVideo.allowed)

        val okVideo = MediaValidation.validateVideo("clip.mp4", "video/mp4", 1_000_000L, 45_000L)
        assertTrue(okVideo.allowed)
        assertFalse(okVideo.isInlineSupported)
    }

    @Test
    fun voiceValidation_rejectsTooShortOrEmptyRecordings() {
        assertFalse(MediaValidation.isVoiceRecordingValid(200L, 2000))
        assertFalse(MediaValidation.isVoiceRecordingValid(2000L, 0))
        assertTrue(MediaValidation.isVoiceRecordingValid(1500L, 4096))
        assertEquals("1:05", MediaValidation.formatDurationMs(65_000L))
    }

    // --- Story 24h Server-Trusted Expiry & Privacy Allowlist ---

    @Test
    fun storyExpiry_trustsServerCreatedAtOverManipulatedExpiresAtMs() {
        val nowMs = 1_700_000_000_000L
        val ttlMs = 24L * 60L * 60L * 1000L
        val oldCreated = Timestamp(Date(nowMs - ttlMs - 60_000L))
        // Even if device tried to pass a fake future expiresAtMs, server createdAt + 24h wins!
        val expiredStory = Story(
            id = "s_old",
            authorUid = "u1",
            createdAt = oldCreated,
            expiresAtMs = nowMs + ttlMs * 10
        )
        assertTrue(expiredStory.isExpired(nowMs))
        assertEquals(0L, expiredStory.remainingMs(nowMs))

        val freshCreated = Timestamp(Date(nowMs - 2L * 60L * 60L * 1000L))
        val freshStory = Story(
            id = "s_new",
            authorUid = "u1",
            createdAt = freshCreated,
            expiresAtMs = nowMs - 10_000L
        )
        assertFalse(freshStory.isExpired(nowMs))
        assertEquals(22L * 60L * 60L * 1000L, freshStory.remainingMs(nowMs))
    }

    @Test
    fun storyPrivacy_enforcesNobodySpecificFriendsAndHiddenExceptions() {
        val allFriends = listOf("f1", "f2", "f3")

        val nobodyMe = UserProfile(uid = "me", privacyStories = PrivacyLevel.NOBODY.name)
        assertEquals(listOf("me"), StoryPrivacyHelper.buildAllowedUids(nobodyMe, allFriends, emptyList()))

        val specificMe = UserProfile(
            uid = "me",
            privacyStories = PrivacyLevel.SPECIFIC.name,
            privacyStoriesAllowUids = listOf("f1", "f3")
        )
        assertEquals(
            listOf("me", "f1"),
            StoryPrivacyHelper.buildAllowedUids(specificMe, allFriends, hiddenUids = listOf("f3"))
        )

        val friendsMe = UserProfile(uid = "me", privacyStories = PrivacyLevel.FRIENDS.name)
        assertEquals(
            listOf("me", "f1", "f3"),
            StoryPrivacyHelper.buildAllowedUids(friendsMe, allFriends, hiddenUids = listOf("f2"))
        )
    }

    @Test
    fun attachmentValidation_rejectsBidiControlSpoofedFilename() {
        val spoofed = "report\u202Efdp.exe"
        val res = MediaValidation.validateAttachment(spoofed, "application/pdf", 2048L)
        assertFalse(res.allowed)
        assertTrue(res.isDangerous)
    }

    @Test
    fun storyPrivacy_formatsRemainingTimeInArabicAndEnglish() {
        assertEquals("متبقٍ 2س 30د", StoryPrivacyHelper.formatRemainingTime(150L * 60_000L, true))
        assertEquals("2h 30m left", StoryPrivacyHelper.formatRemainingTime(150L * 60_000L, false))
        assertEquals("منتهية", StoryPrivacyHelper.formatRemainingTime(0L, true))
        assertEquals("Expired", StoryPrivacyHelper.formatRemainingTime(0L, false))
    }

    // --- Compose UI Tests ---

    @Test
    fun storiesScreen_showsLiveNamesOwnerViewersDialogAndSeparatesExpiredStories() {
        val nowMs = System.currentTimeMillis()
        val me = UserProfile(uid = "me", username = "magdy", displayName = "Magdy")
        val myActive = Story(
            id = "st_active",
            authorUid = "me",
            authorUsername = "magdy",
            authorDisplayName = "Old Me",
            caption = "Active Status",
            viewerUids = listOf("u2"),
            createdAt = Timestamp(Date(nowMs - 60_000L)),
            expiresAtMs = nowMs + 86_000_000L
        )
        val myExpired = Story(
            id = "st_expired",
            authorUid = "me",
            authorUsername = "magdy",
            authorDisplayName = "Old Me",
            caption = "Old Expired",
            createdAt = Timestamp(Date(nowMs - 26L * 3600_000L)),
            expiresAtMs = nowMs - 2L * 3600_000L
        )
        val friendStory = Story(
            id = "st_friend",
            authorUid = "u2",
            authorUsername = "old_ali",
            authorDisplayName = "Old Ali Name",
            caption = "Hello from Ali",
            allowedUids = listOf("u2", "me"),
            createdAt = Timestamp(Date(nowMs - 30_000L)),
            expiresAtMs = nowMs + 86_000_000L
        )
        val peerDir = PeerDirectoryState(
            displayNameByUid = mapOf("u2" to "Ali Live"),
            usernameByUid = mapOf("u2" to "new_ali")
        )
        val contacts = (1..10).map { i ->
            ContactEntry(friendUid = "f$i", friendUsername = "friend$i", friendDisplayName = "Friend $i", relation = ContactRelation.FRIEND.name)
        }

        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                RysalTheme {
                    StoriesScreen(
                        me = me,
                        stories = listOf(myActive, myExpired, friendStory),
                        contacts = contacts,
                        onPostStory = { _, _, _, _ -> },
                        onViewStory = {},
                        onArchiveStory = { _, _ -> },
                        onDeleteStory = {},
                        peerDir = peerDir
                    )
                }
            }
        }

        // Live name from peerDir replaces stale story name (present in strip & recent list)
        assertTrue(composeRule.onAllNodesWithText("Ali Live", substring = true).fetchSemanticsNodes().isNotEmpty())
        val verticalList = hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        // Expired story appears under Archive & expired (scroll LazyColumn into view if below fold)
        composeRule.onNode(verticalList).performScrollToNode(hasText("Archive & expired (1)"))
        composeRule.onNodeWithText("Archive & expired (1)").assertIsDisplayed()
        // Scroll back to active story row and open owner-only viewers dialog
        composeRule.onNode(verticalList).performScrollToNode(hasText("Active Status"))
        composeRule.onNodeWithTag("story_row_viewers_st_active").performClick()
        composeRule.onNodeWithText("Story viewers (1)").assertIsDisplayed()
        composeRule.onNodeWithText("@new_ali").assertIsDisplayed()
    }

    @Test
    fun messageBubble_triggersOnOpenAttachmentForFileAndShowsVoiceControls() {
        var openedId: String? = null
        val fileMsg = ChatMessage(
            id = "m_file",
            conversationId = "c1",
            senderUid = "u2",
            senderName = "Ali",
            type = MessageType.FILE.name,
            text = "proposal.pdf",
            attachmentName = "proposal.pdf",
            attachmentMime = "application/pdf",
            attachmentSizeBytes = 2048L
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
                RysalTheme {
                    MessageBubbleItem(
                        msg = fileMsg,
                        isMine = false,
                        isGroup = false,
                        isPlaying = false,
                        playbackSpeed = 1.0f,
                        onPlayToggle = {},
                        onCycleSpeed = {},
                        onOpenImage = {},
                        onReply = {},
                        onEdit = {},
                        onForward = {},
                        onPin = {},
                        onDeleteForMe = {},
                        onDeleteForAll = {},
                        onCopy = {},
                        onOpenAttachment = { openedId = it.id }
                    )
                }
            }
        }

        assertNull(openedId)
        composeRule.onNodeWithTag("attachment_card_m_file").performClick()
        assertEquals("m_file", openedId)
        composeRule.onNodeWithText("PDF • 2 KB").assertIsDisplayed()
    }
}
