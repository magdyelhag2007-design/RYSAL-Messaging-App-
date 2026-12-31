package com.example

import com.example.data.calls.RTC_SIGNAL_ATTACHMENT_NAME
import com.example.data.calls.RTC_SIGNAL_MIME
import com.example.data.calls.RTC_SIGNAL_TEXT_MARKER
import com.example.data.firebase.PRESENCE_ATTACHMENT_NAME
import com.example.data.firebase.PRESENCE_MIME
import com.example.data.firebase.PRESENCE_STALE_MS
import com.example.data.firebase.PRESENCE_TEXT_MARKER
import com.example.data.firebase.PresencePacket
import com.example.data.firebase.formatLastSeenLabel
import com.example.data.firebase.isHiddenSystemMessage
import com.example.data.firebase.isPresenceMessage
import com.example.data.model.ChatMessage
import com.example.data.model.PrivacyLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RysalPresenceAndReceiptsTest {

    @Test
    fun presencePacket_roundTripJson_preservesVisibleFields() {
        val now = 1_750_000_000_000L
        val original = PresencePacket(
            uid = "uid_friend_1",
            online = true,
            lastSeenMs = now,
            privacy = PrivacyLevel.FRIENDS.name
        )
        val decoded = PresencePacket.fromJson(original.toJson())
        assertNotNull(decoded)
        assertEquals("uid_friend_1", decoded!!.uid)
        assertTrue(decoded.online)
        assertEquals(now, decoded.lastSeenMs)
        assertEquals(PrivacyLevel.FRIENDS.name, decoded.privacy)
        assertFalse(decoded.isHiddenByPrivacy)
    }

    @Test
    fun presencePacket_nobodyPrivacy_zeroesOnlineAndLastSeen() {
        val now = 1_750_000_000_000L
        val hidden = PresencePacket(
            uid = "uid_private",
            online = true,
            lastSeenMs = now,
            privacy = PrivacyLevel.NOBODY.name
        )
        val json = hidden.toJson()
        val decoded = PresencePacket.fromJson(json)
        assertNotNull(decoded)
        assertTrue(decoded!!.isHiddenByPrivacy)
        assertFalse(decoded.online)
        assertEquals(0L, decoded.lastSeenMs)
        assertFalse(decoded.isActivelyOnline(now))

        // Even if a tampered JSON sets online=true with NOBODY privacy, decoder enforces privacy
        val tampered = """{"v":1,"uid":"uid_private","privacy":"NOBODY","online":true,"lastSeenMs":$now}"""
        val decodedTampered = PresencePacket.fromJson(tampered)
        assertNotNull(decodedTampered)
        assertFalse(decodedTampered!!.online)
        assertEquals(0L, decodedTampered.lastSeenMs)
        assertFalse(decodedTampered.isActivelyOnline(now))
    }

    @Test
    fun presencePacket_fromJson_handlesMalformedAndMissingUid() {
        assertNull(PresencePacket.fromJson(null))
        assertNull(PresencePacket.fromJson(""))
        assertNull(PresencePacket.fromJson("   "))
        assertNull(PresencePacket.fromJson("{broken json"))
        assertNull(PresencePacket.fromJson("""{"online":true,"lastSeenMs":12345}"""))
        assertNull(PresencePacket.fromJson("""{"uid":"","online":true,"lastSeenMs":12345}"""))
    }

    @Test
    fun isActivelyOnline_respectsStalenessAndOfflineFlag() {
        val now = 1_750_000_000_000L
        val fresh = PresencePacket("u1", online = true, lastSeenMs = now - 10_000L, privacy = PrivacyLevel.EVERYONE.name)
        assertTrue(fresh.isActivelyOnline(now))

        val slightFuture = PresencePacket("u1", online = true, lastSeenMs = now + 5_000L, privacy = PrivacyLevel.FRIENDS.name)
        assertTrue(slightFuture.isActivelyOnline(now))

        val stale = PresencePacket("u1", online = true, lastSeenMs = now - PRESENCE_STALE_MS - 1_000L, privacy = PrivacyLevel.EVERYONE.name)
        assertFalse(stale.isActivelyOnline(now))

        val farFuture = PresencePacket("u1", online = true, lastSeenMs = now + 60_000L, privacy = PrivacyLevel.EVERYONE.name)
        assertFalse(farFuture.isActivelyOnline(now))

        val offline = PresencePacket("u1", online = false, lastSeenMs = now - 1_000L, privacy = PrivacyLevel.EVERYONE.name)
        assertFalse(offline.isActivelyOnline(now))
    }

    @Test
    fun formatLastSeenLabel_handlesOnlineTodayYesterdayOlderAndHidden() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 15, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = nowCal.timeInMillis

        // Null / hidden / zero timestamp
        assertNull(formatLastSeenLabel(null, isArabic = true, nowMs = now))
        assertNull(formatLastSeenLabel(PresencePacket("u1", true, now, PrivacyLevel.NOBODY.name), isArabic = true, nowMs = now))
        assertNull(formatLastSeenLabel(PresencePacket("u1", false, 0L, PrivacyLevel.FRIENDS.name), isArabic = false, nowMs = now))

        // Online
        val onlinePkt = PresencePacket("u1", true, now - 5_000L, PrivacyLevel.EVERYONE.name)
        assertEquals("متصل الآن", formatLastSeenLabel(onlinePkt, isArabic = true, nowMs = now))
        assertEquals("online", formatLastSeenLabel(onlinePkt, isArabic = false, nowMs = now))

        // Today
        val earlierToday = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 15)
        }.timeInMillis
        val todayPkt = PresencePacket("u1", false, earlierToday, PrivacyLevel.FRIENDS.name)
        val todayAr = formatLastSeenLabel(todayPkt, isArabic = true, nowMs = now)
        val todayEn = formatLastSeenLabel(todayPkt, isArabic = false, nowMs = now)
        assertNotNull(todayAr)
        assertTrue(todayAr!!.startsWith("آخر ظهور اليوم الساعة "))
        assertNotNull(todayEn)
        assertTrue(todayEn!!.startsWith("last seen today at "))

        // Yesterday
        val yesterday = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -1)
            set(Calendar.HOUR_OF_DAY, 20)
            set(Calendar.MINUTE, 45)
        }.timeInMillis
        val yestPkt = PresencePacket("u1", false, yesterday, PrivacyLevel.FRIENDS.name)
        assertTrue(formatLastSeenLabel(yestPkt, isArabic = true, nowMs = now)!!.startsWith("آخر ظهور أمس الساعة "))
        assertTrue(formatLastSeenLabel(yestPkt, isArabic = false, nowMs = now)!!.startsWith("last seen yesterday at "))

        // Older date (10 days ago -> 05/03/2026)
        val older = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -10)
            set(Calendar.HOUR_OF_DAY, 11)
            set(Calendar.MINUTE, 5)
        }.timeInMillis
        val olderPkt = PresencePacket("u1", false, older, PrivacyLevel.EVERYONE.name)
        assertTrue(formatLastSeenLabel(olderPkt, isArabic = true, nowMs = now)!!.startsWith("آخر ظهور 05/03/2026 الساعة "))
        assertTrue(formatLastSeenLabel(olderPkt, isArabic = false, nowMs = now)!!.startsWith("last seen 05/03/2026 at "))
    }

    @Test
    fun isPresenceAndHiddenSystemMessage_filtersOnlyBeaconsAndSignals() {
        val presenceByName = ChatMessage(
            id = "presence_u1",
            type = "SYSTEM",
            text = PRESENCE_TEXT_MARKER,
            attachmentName = PRESENCE_ATTACHMENT_NAME
        )
        val presenceByMime = ChatMessage(
            id = "presence_u2",
            type = "SYSTEM",
            text = PRESENCE_TEXT_MARKER,
            attachmentMime = PRESENCE_MIME
        )
        val rtcSignal = ChatMessage(
            id = "sig_1",
            type = "SYSTEM",
            text = RTC_SIGNAL_TEXT_MARKER,
            attachmentName = RTC_SIGNAL_ATTACHMENT_NAME,
            attachmentMime = RTC_SIGNAL_MIME
        )
        val normalSystem = ChatMessage(id = "sys_1", type = "SYSTEM", text = "Group created")
        val textMsg = ChatMessage(id = "m1", type = "TEXT", text = "Hi", attachmentName = PRESENCE_ATTACHMENT_NAME)
        val voiceMsg = ChatMessage(id = "m2", type = "VOICE", text = "")
        val imageMsg = ChatMessage(id = "m3", type = "IMAGE", text = "")
        val videoMsg = ChatMessage(id = "m4", type = "VIDEO", text = "")
        val fileMsg = ChatMessage(id = "m5", type = "FILE", text = "doc.pdf")

        assertTrue(isPresenceMessage(presenceByName))
        assertTrue(isPresenceMessage(presenceByMime))
        assertFalse(isPresenceMessage(rtcSignal))
        assertFalse(isPresenceMessage(normalSystem))
        assertFalse(isPresenceMessage(textMsg))

        assertTrue(isHiddenSystemMessage(presenceByName))
        assertTrue(isHiddenSystemMessage(presenceByMime))
        assertTrue(isHiddenSystemMessage(rtcSignal))
        assertFalse(isHiddenSystemMessage(normalSystem))
        assertFalse(isHiddenSystemMessage(textMsg))
        assertFalse(isHiddenSystemMessage(voiceMsg))
        assertFalse(isHiddenSystemMessage(imageMsg))
        assertFalse(isHiddenSystemMessage(videoMsg))
        assertFalse(isHiddenSystemMessage(fileMsg))
    }
}
