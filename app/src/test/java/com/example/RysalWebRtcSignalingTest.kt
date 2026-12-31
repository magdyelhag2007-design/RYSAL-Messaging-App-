package com.example

import com.example.data.calls.RTC_SIGNAL_ATTACHMENT_NAME
import com.example.data.calls.RTC_SIGNAL_MAX_AGE_MS
import com.example.data.calls.RTC_SIGNAL_MIME
import com.example.data.calls.RTC_SIGNAL_TEXT_MARKER
import com.example.data.calls.RtcIcePayload
import com.example.data.calls.RtcSignalKind
import com.example.data.calls.RtcSignalPacket
import com.example.data.calls.RysalIceConfig
import com.example.data.calls.isRtcSignalMessage
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RysalWebRtcSignalingTest {

    @Test
    fun allSevenSignalKinds_roundTripJsonFaithfully() {
        val now = 1_750_000_000_000L
        RtcSignalKind.entries.forEach { kind ->
            val original = RtcSignalPacket(
                callId = "rtc_call_${kind.name.lowercase()}",
                kind = kind,
                callType = if (kind == RtcSignalKind.OFFER || kind == RtcSignalKind.ANSWER) CallType.VIDEO else CallType.AUDIO,
                callerUid = "uid_magdy",
                callerName = "Magdy Owner",
                calleeUid = "uid_friend",
                calleeName = "Friend User",
                sdp = if (kind == RtcSignalKind.OFFER || kind == RtcSignalKind.ANSWER) "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n" else null,
                ice = if (kind == RtcSignalKind.ICE) RtcIcePayload(sdpMid = "0", sdpMLineIndex = 0, candidate = "candidate:1 1 UDP 2122260223 192.168.1.5 54400 typ host") else null,
                tsMs = now
            )

            val json = original.toJson()
            val decoded = RtcSignalPacket.fromJson(json)
            assertNotNull("Decoded packet must not be null for $kind", decoded)
            assertEquals(original.callId, decoded!!.callId)
            assertEquals(original.kind, decoded.kind)
            assertEquals(original.callType, decoded.callType)
            assertEquals(original.callerUid, decoded.callerUid)
            assertEquals(original.callerName, decoded.callerName)
            assertEquals(original.calleeUid, decoded.calleeUid)
            assertEquals(original.calleeName, decoded.calleeName)
            assertEquals(original.sdp, decoded.sdp)
            assertEquals(original.ice, decoded.ice)
            assertEquals(original.tsMs, decoded.tsMs)
        }
    }

    @Test
    fun signalPacket_fromJson_handlesMalformedAndMissingFieldsSafely() {
        assertNull(RtcSignalPacket.fromJson(null))
        assertNull(RtcSignalPacket.fromJson(""))
        assertNull(RtcSignalPacket.fromJson("not valid json {{{"))
        assertNull(RtcSignalPacket.fromJson("""{"kind":"OFFER","callerUid":"a","calleeUid":"b"}""")) // missing callId
        assertNull(RtcSignalPacket.fromJson("""{"callId":"c1","kind":"UNKNOWN_KIND","callerUid":"a","calleeUid":"b"}"""))
        assertNull(RtcSignalPacket.fromJson("""{"callId":"c1","kind":"OFFER","calleeUid":"b"}""")) // missing callerUid
        assertNull(RtcSignalPacket.fromJson("""{"callId":"c1","kind":"OFFER","callerUid":"a"}""")) // missing calleeUid
    }

    @Test
    fun signalFreshness_acceptsRecentAndRejectsStaleOrFarFuture() {
        val now = 1_750_000_000_000L
        val fresh = RtcSignalPacket("c1", RtcSignalKind.OFFER, CallType.AUDIO, "a", "A", "b", tsMs = now - 5_000L)
        assertTrue(fresh.isFresh(nowMs = now))

        val slightClockSkewFuture = RtcSignalPacket("c1", RtcSignalKind.OFFER, CallType.AUDIO, "a", "A", "b", tsMs = now + 5_000L)
        assertTrue(slightClockSkewFuture.isFresh(nowMs = now))

        val stale = RtcSignalPacket("c1", RtcSignalKind.OFFER, CallType.AUDIO, "a", "A", "b", tsMs = now - RTC_SIGNAL_MAX_AGE_MS - 1_000L)
        assertFalse(stale.isFresh(nowMs = now))

        val farFuture = RtcSignalPacket("c1", RtcSignalKind.OFFER, CallType.AUDIO, "a", "A", "b", tsMs = now + 60_000L)
        assertFalse(farFuture.isFresh(nowMs = now))
    }

    @Test
    fun iceConfig_defaultsToStunOnlyAndParsesValidTurnRelay() {
        val stunOnly = RysalIceConfig.build()
        assertFalse(stunOnly.hasTurnRelay)
        assertEquals("STUN P2P", stunOnly.summaryLabel)
        assertEquals(1, stunOnly.endpoints.size)
        assertTrue(stunOnly.endpoints.first().urls.all { it.startsWith("stun:") })

        val invalidTurnScheme = RysalIceConfig.build(turnUrl = "https://example.com:443", turnUsername = "u", turnCredential = "p")
        assertFalse(invalidTurnScheme.hasTurnRelay)
        assertEquals("STUN P2P", invalidTurnScheme.summaryLabel)

        val validTurn = RysalIceConfig.build(turnUrl = "turns:turn.example.com:5349?transport=tcp", turnUsername = "rysal", turnCredential = "secret123")
        assertTrue(validTurn.hasTurnRelay)
        assertEquals("STUN + TURN", validTurn.summaryLabel)
        assertEquals(2, validTurn.endpoints.size)
        assertEquals("rysal", validTurn.endpoints[1].username)
        assertEquals("secret123", validTurn.endpoints[1].credential)
    }

    @Test
    fun isRtcSignalMessage_filtersOnlyWebRtcSignalingDocs() {
        val byName = ChatMessage(
            id = "s1",
            type = "SYSTEM",
            text = RTC_SIGNAL_TEXT_MARKER,
            attachmentName = RTC_SIGNAL_ATTACHMENT_NAME
        )
        val byMime = ChatMessage(
            id = "s2",
            type = "SYSTEM",
            text = RTC_SIGNAL_TEXT_MARKER,
            attachmentMime = RTC_SIGNAL_MIME
        )
        val normalSystemMsg = ChatMessage(
            id = "sys1",
            type = "SYSTEM",
            text = "Magdy created group"
        )
        val normalTextMsg = ChatMessage(
            id = "t1",
            type = "TEXT",
            text = "Hello",
            attachmentName = RTC_SIGNAL_ATTACHMENT_NAME
        )

        assertTrue(isRtcSignalMessage(byName))
        assertTrue(isRtcSignalMessage(byMime))
        assertFalse(isRtcSignalMessage(normalSystemMsg))
        assertFalse(isRtcSignalMessage(normalTextMsg))
    }

    @Test
    fun iceRestartFlag_roundTripsJsonProperly() {
        val original = RtcSignalPacket(
            callId = "call_restart_1",
            kind = RtcSignalKind.OFFER,
            callType = CallType.VIDEO,
            callerUid = "u1",
            callerName = "Caller",
            calleeUid = "u2",
            calleeName = "Callee",
            sdp = "v=0\r\n",
            tsMs = 1_750_000_000_000L,
            isIceRestart = true
        )
        val decoded = RtcSignalPacket.fromJson(original.toJson())
        assertNotNull(decoded)
        assertTrue(decoded!!.isIceRestart)

        val normal = original.copy(isIceRestart = false)
        assertFalse(RtcSignalPacket.fromJson(normal.toJson())!!.isIceRestart)
    }

    @Test
    fun signalFreshnessWithServerTs_handlesClockDriftBetweenPhones() {
        val now = 1_750_000_000_000L
        // Sender device clock is 1 hour off, but Firestore server timestamp is 5 seconds ago -> MUST be fresh!
        val driftedPhoneOffer = RtcSignalPacket(
            callId = "call_drift_1",
            kind = RtcSignalKind.OFFER,
            callType = CallType.AUDIO,
            callerUid = "u1",
            callerName = "A",
            calleeUid = "u2",
            tsMs = now - 3_600_000L
        )
        assertTrue(driftedPhoneOffer.isFreshWithServerTs(serverCreatedAtMs = now - 5_000L, nowMs = now))

        // Server timestamp older than 90s default window -> MUST be rejected
        assertFalse(driftedPhoneOffer.isFreshWithServerTs(serverCreatedAtMs = now - 95_000L, nowMs = now))
        // Explicit tighter maxAgeMs window is also honored
        assertFalse(driftedPhoneOffer.isFreshWithServerTs(serverCreatedAtMs = now - 50_000L, nowMs = now, maxAgeMs = RTC_SIGNAL_MAX_AGE_MS))
    }

    @Test
    fun peerDirectoryState_resolvesOwnerVerificationAndAvatarsAccurately() {
        val dir = com.example.data.firebase.PeerDirectoryState(
            ownerUid = "owner_magdy_uid",
            ownerUsername = "magdy",
            verifiedUids = setOf("vip_uid"),
            verifiedUsernames = setOf("vip_user"),
            avatarByUid = mapOf("owner_magdy_uid" to "BASE64_OWNER", "vip_uid" to "BASE64_VIP"),
            avatarByUsername = mapOf("vip_user" to "BASE64_VIP")
        )

        // Sole owner is ALWAYS original owner AND permanently verified (even without being in verifiedUids)
        assertTrue(dir.isOriginalOwner("owner_magdy_uid"))
        assertFalse(dir.isOriginalOwner("other", "@Magdy"))
        assertTrue(dir.isVerified("owner_magdy_uid"))
        assertEquals("BASE64_OWNER", dir.avatarFor("owner_magdy_uid"))

        // Granted VIP user is verified (NOT original owner); avatar lookup uses UID only.
        assertFalse(dir.isOriginalOwner("vip_uid", "vip_user"))
        assertTrue(dir.isVerified("vip_uid"))
        assertFalse(dir.isVerified(null, "@VIP_USER"))
        assertEquals("BASE64_VIP", dir.avatarFor("vip_uid", "vip_user"))
            assertNull(dir.avatarFor("unknown_uid", "vip_user"))

        // Regular user is neither original owner nor verified
        assertFalse(dir.isOriginalOwner("regular_uid", "regular"))
        assertFalse(dir.isVerified("regular_uid", "regular"))
        assertNull(dir.avatarFor("regular_uid", "regular"))
    }
}

