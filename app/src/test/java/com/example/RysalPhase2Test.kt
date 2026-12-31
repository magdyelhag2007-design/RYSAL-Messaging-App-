package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.calls.CallNetworkStats
import com.example.data.firebase.PeerDirectoryState
import com.example.data.local.AppPreferences
import com.example.data.local.CachedConversationEntity
import com.example.data.local.CachedMessageEntity
import com.example.data.local.MessageDraftEntity
import com.example.data.local.StorageManager
import com.example.data.media.VoiceNoteManager
import com.example.data.model.UsernameIndex
import com.example.data.security.EncryptedBackupManager
import com.example.data.security.GroupAntiSpamEngine
import com.example.data.security.SecurityGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RysalPhase2Test {

    @Test
    fun security_guard_url_analysis_flags_risky_patterns() {
        val urls = SecurityGuard.extractUrls("Visit https://example.com or http://192.168.1.5/login and bit.ly/abc123.")
        assertEquals(3, urls.size)

        val safe = SecurityGuard.analyzeUrl("https://developer.android.com/docs")
        assertFalse(safe.isSuspicious)
        assertTrue(safe.reasons.isEmpty())

        val httpIp = SecurityGuard.analyzeUrl("http://192.168.0.1/rysal-verify")
        assertTrue(httpIp.isSuspicious)
        assertTrue(httpIp.reasons.size >= 2)

        val shortener = SecurityGuard.analyzeUrl("https://bit.ly/free-gift")
        assertTrue(shortener.isSuspicious)

        val masked = SecurityGuard.analyzeUrl("https://trusted.com@evil.xyz/reset-password")
        assertTrue(masked.isSuspicious)

        val puny = SecurityGuard.analyzeUrl("https://xn--rysl-9qa.com")
        assertTrue(puny.isSuspicious)
    }

    @Test
    fun security_guard_file_safety_catches_executables_and_double_extensions() {
        assertFalse(SecurityGuard.analyzeFileName("invoice_2026.pdf").isDangerous)
        assertFalse(SecurityGuard.analyzeFileName("photo.jpg").isDangerous)
        assertFalse(SecurityGuard.analyzeFileName(null).isDangerous)

        val apk = SecurityGuard.analyzeFileName("update.apk")
        assertTrue(apk.isDangerous)
        assertNotNull(apk.reason)

        val doubleExt = SecurityGuard.analyzeFileName("salary.pdf.exe")
        assertTrue(doubleExt.isDangerous)
        assertTrue(doubleExt.reason!!.contains("مزدوج"))
    }

    @Test
    fun security_guard_impersonation_protects_owner_and_verified_without_false_positives() {
        val ownerCard = UsernameIndex(
            uid = "owner_uid",
            username = "magdy",
            displayName = "Magdy Official"
        )
        val peerDir = PeerDirectoryState(
            ownerUid = "owner_uid",
            ownerUsername = "magdy",
            ownerCard = ownerCard,
            verifiedUids = setOf("ver_uid"),
            verifiedUsernames = setOf("ahmed_vip")
        )

        // Official OWNER and verified users never trigger warnings
        assertNull(SecurityGuard.checkImpersonation("owner_uid", "magdy", "Magdy Official", peerDir))
        assertNull(SecurityGuard.checkImpersonation("ver_uid", "ahmed_vip", "Ahmed", peerDir))

        // Lookalike username using confusable digits triggers cautious warning
        val lookalike = SecurityGuard.checkImpersonation("fake_1", "m4gdy", "Someone", peerDir)
        assertNotNull(lookalike)
        assertEquals("magdy", lookalike!!.officialUsername)

        // Unverified official-brand term triggers warning
        val brandSpoof = SecurityGuard.checkImpersonation("fake_2", "rysal_help", "Support", peerDir)
        assertNotNull(brandSpoof)

        // Regular unrelated friend triggers no warning
        assertNull(SecurityGuard.checkImpersonation("u_normal", "sara_99", "Sara Hassan", peerDir))
    }

    @Test
    fun group_anti_spam_blocks_duplicate_and_burst_and_resets() {
        val grp = "grp_test_spam"
        GroupAntiSpamEngine.reset(grp)
        val base = 1_000_000L

        assertFalse(GroupAntiSpamEngine.check(grp, "مرحبا", base).isSpam)
        assertFalse(GroupAntiSpamEngine.check(grp, "مرحبا", base + 500).isSpam)
        assertFalse(GroupAntiSpamEngine.check(grp, "مرحبا", base + 1000).isSpam)
        assertTrue(GroupAntiSpamEngine.check(grp, "مرحبا", base + 1500).isSpam)

        // Two suspicious links in one message flagged immediately
        assertTrue(
            GroupAntiSpamEngine.check(
                grp,
                "http://10.0.0.1/a and https://bit.ly/free-gift",
                base + 20_000
            ).isSpam
        )

        // Rapid burst of distinct messages flagged after 6 in 12s window
        GroupAntiSpamEngine.reset(grp)
        for (i in 1..6) {
            assertFalse(GroupAntiSpamEngine.check(grp, "msg $i", base + i * 200L).isSpam)
        }
        assertTrue(GroupAntiSpamEngine.check(grp, "msg 7", base + 1500L).isSpam)
    }

    @Test
    fun encrypted_backup_round_trip_and_tamper_rejection() {
        val convs = listOf(
            CachedConversationEntity(
                id = "dm_a_b",
                type = "DIRECT",
                title = "Bob",
                lastMessageText = "سلام",
                lastMessageType = "TEXT",
                lastMessageAtMs = 123456L,
                pinned = true,
                archived = false,
                muted = false
            )
        )
        val msgs = listOf(
            CachedMessageEntity(
                id = "m1",
                conversationId = "dm_a_b",
                senderUid = "a",
                senderName = "Alice",
                text = "رسالة سرية جدًا",
                type = "TEXT",
                status = "READ",
                createdAtMs = 123456L,
                voiceDurationSec = 0L,
                attachmentName = "",
                pendingUpload = false,
                retryCount = 0
            )
        )
        val drafts = listOf(
            MessageDraftEntity(conversationId = "dm_a_b", text = "مسودة غير مرسلة", updatedAtMs = 999L)
        )

        val envelope = EncryptedBackupManager.encryptBackup(
            passphrase = "StrongPassword#2026",
            ownerUsername = "magdy",
            conversations = convs,
            messages = msgs,
            drafts = drafts
        )
        assertFalse(envelope.contains("رسالة سرية جدًا"))
        assertTrue(envelope.contains("AES-256-GCM"))

        val restored = EncryptedBackupManager.decryptBackup("StrongPassword#2026", envelope)
        assertEquals("magdy", restored.ownerUsername)
        assertEquals(1, restored.conversations.size)
        assertEquals("رسالة سرية جدًا", restored.messages.first().text)
        assertEquals("مسودة غير مرسلة", restored.drafts.first().text)

        var wrongFailed = false
        try {
            EncryptedBackupManager.decryptBackup("WrongPassword!", envelope)
        } catch (_: SecurityException) {
            wrongFailed = true
        }
        assertTrue(wrongFailed)

        var shortFailed = false
        try {
            EncryptedBackupManager.encryptBackup("123", "magdy", convs, msgs, drafts)
        } catch (_: IllegalArgumentException) {
            shortFailed = true
        }
        assertTrue(shortFailed)
    }

    @Test
    fun storage_manager_scans_and_blocks_deletion_outside_cache() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val voiceDir = File(ctx.cacheDir, "voice_notes").apply { mkdirs() }
        val voiceFile = File(voiceDir, "sample.m4a").apply { writeBytes(ByteArray(2048) { 1 }) }
        val outsideFile = File(ctx.filesDir, "must_keep.txt").apply { writeText("important") }

        val report = StorageManager.scan(ctx)
        assertTrue(report.voiceBytes >= 2048L)

        // Path outside cacheDir must NOT be deleted
        val freedOutside = StorageManager.deleteItems(ctx, listOf(outsideFile.absolutePath))
        assertEquals(0L, freedOutside)
        assertTrue(outsideFile.exists())

        // Clearing voice cache removes voice file safely
        val freedVoice = StorageManager.clearVoiceCache(ctx)
        assertTrue(freedVoice >= 2048L)
        assertFalse(voiceFile.exists())

        outsideFile.delete()
    }

    @Test
    fun voice_speed_steps_call_stats_and_timed_mute_logic() {
        val steps = VoiceNoteManager.SPEED_STEPS
        assertTrue(steps.contains(0.5f))
        assertTrue(steps.contains(1.0f))
        assertTrue(steps.contains(2.0f))
        assertTrue(steps.contains(3.0f))
        assertEquals(steps.sorted(), steps)

        val defaultStats = CallNetworkStats()
        assertEquals(2, defaultStats.qualityLevel)

        val now = 5_000_000L
        val prefs = AppPreferences(
            chatMutedUntilMs = mapOf(
                "perm" to Long.MAX_VALUE,
                "future" to now + 60_000L,
                "expired" to now - 10_000L
            )
        )
        assertTrue(prefs.isChatMutedNow("perm", now))
        assertTrue(prefs.isChatMutedNow("future", now))
        assertFalse(prefs.isChatMutedNow("expired", now))
        assertFalse(prefs.isChatMutedNow("unknown", now))
    }

    @Test
    fun security_guard_flags_unicode_bidi_filename_spoofing() {
        val spoofed = SecurityGuard.analyzeFileName("invoice\u202Efdp.apk")
        assertTrue(spoofed.isDangerous)
        assertNotNull(spoofed.reason)
        assertFalse(spoofed.fileName.contains('\u202E'))

        val sanitizedDisplay = com.example.data.media.MediaHelper.sanitizeDisplayFileName("../secret\\doc\u202E.pdf")
        assertFalse(sanitizedDisplay.contains('/'))
        assertFalse(sanitizedDisplay.contains('\\'))
        assertFalse(sanitizedDisplay.contains('\u202E'))

        val safeVoiceId = VoiceNoteManager.sanitizeCacheId("../../etc/passwd")
        assertFalse(safeVoiceId.contains('/'))
        assertFalse(safeVoiceId.contains('.'))
    }

    @Test
    fun encrypted_backup_rejects_invalid_salt_iv_iter_and_truncated_cipher() {
        val badSaltJson = """
            {"app":"RYSAL_E2EE_BACKUP","v":1,"kdf":"PBKDF2WithHmacSHA256","iter":120000,"cipher":"AES-256-GCM","salt":"AAAA","iv":"AAAAAAAAAAAAAAAA","data":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"}
        """.trimIndent()
        var badSaltFailed = false
        try {
            EncryptedBackupManager.decryptBackup("StrongPassword#2026", badSaltJson)
        } catch (_: IllegalArgumentException) {
            badSaltFailed = true
        }
        assertTrue(badSaltFailed)

        val badIterJson = """
            {"app":"RYSAL_E2EE_BACKUP","v":1,"kdf":"PBKDF2WithHmacSHA256","iter":100,"cipher":"AES-256-GCM","salt":"AAAAAAAAAAAAAAAAAAAAAA==","iv":"AAAAAAAAAAAAAAAA","data":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"}
        """.trimIndent()
        var badIterFailed = false
        try {
            EncryptedBackupManager.decryptBackup("StrongPassword#2026", badIterJson)
        } catch (_: IllegalArgumentException) {
            badIterFailed = true
        }
        assertTrue(badIterFailed)
    }

    @Test
    fun group_anti_spam_prunes_across_many_groups() {
        val base = 2_000_000L
        for (i in 1..80) {
            assertFalse(GroupAntiSpamEngine.check("grp_prune_$i", "hello $i", base + i).isSpam)
        }
        // Still cleanly detects spam on latest group
        val hot = "grp_prune_80"
        assertFalse(GroupAntiSpamEngine.check(hot, "repeat", base + 100).isSpam)
        assertFalse(GroupAntiSpamEngine.check(hot, "repeat", base + 200).isSpam)
        assertFalse(GroupAntiSpamEngine.check(hot, "repeat", base + 300).isSpam)
        assertTrue(GroupAntiSpamEngine.check(hot, "repeat", base + 400).isSpam)
        GroupAntiSpamEngine.reset(hot)
    }
}
