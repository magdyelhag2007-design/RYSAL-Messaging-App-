package com.example.data.calls

import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import org.json.JSONObject

const val RTC_SIGNAL_ATTACHMENT_NAME = "rysal_rtc_signal"
const val RTC_SIGNAL_MIME = "application/rysal-rtc+json"
const val RTC_SIGNAL_TEXT_MARKER = "RTC_SIGNAL"
const val RTC_SIGNAL_MAX_AGE_MS = 45_000L

enum class RtcSignalKind {
    OFFER,
    ANSWER,
    ICE,
    RINGING,
    REJECT,
    BUSY,
    HANGUP
}

data class RtcIcePayload(
    val sdpMid: String,
    val sdpMLineIndex: Int,
    val candidate: String
)

data class RtcSignalPacket(
    val callId: String,
    val kind: RtcSignalKind,
    val callType: CallType,
    val callerUid: String,
    val callerName: String,
    val calleeUid: String,
    val calleeName: String = "",
    val sdp: String? = null,
    val ice: RtcIcePayload? = null,
    val tsMs: Long = System.currentTimeMillis(),
    val isIceRestart: Boolean = false
) {
    fun toJson(): String {
        val obj = JSONObject()
        obj.put("v", 1)
        obj.put("callId", callId)
        obj.put("kind", kind.name)
        obj.put("callType", callType.name)
        obj.put("callerUid", callerUid)
        obj.put("callerName", callerName.take(60))
        obj.put("calleeUid", calleeUid)
        obj.put("calleeName", calleeName.take(60))
        obj.put("tsMs", tsMs)
        if (isIceRestart) obj.put("iceRestart", true)
        if (!sdp.isNullOrBlank()) obj.put("sdp", sdp)
        if (ice != null) {
            obj.put(
                "ice",
                JSONObject().apply {
                    put("sdpMid", ice.sdpMid)
                    put("sdpMLineIndex", ice.sdpMLineIndex)
                    put("candidate", ice.candidate)
                }
            )
        }
        return obj.toString()
    }

    fun isFresh(nowMs: Long = System.currentTimeMillis(), maxAgeMs: Long = RTC_SIGNAL_MAX_AGE_MS): Boolean {
        val age = nowMs - tsMs
        return age in -15_000L..maxAgeMs
    }

    fun isFreshWithServerTs(
        serverCreatedAtMs: Long?,
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = 90_000L
    ): Boolean {
        if (serverCreatedAtMs != null && serverCreatedAtMs > 0L) {
            val age = nowMs - serverCreatedAtMs
            return age in -30_000L..maxAgeMs
        }
        return isFresh(nowMs = nowMs, maxAgeMs = maxAgeMs)
    }

    companion object {
        fun fromJson(raw: String?): RtcSignalPacket? {
            if (raw.isNullOrBlank()) return null
            return try {
                val obj = JSONObject(raw)
                val callId = obj.optString("callId").takeIf { it.isNotBlank() } ?: return null
                val kind = enumValues<RtcSignalKind>().firstOrNull { it.name == obj.optString("kind") } ?: return null
                val callType = enumValues<CallType>().firstOrNull { it.name == obj.optString("callType") } ?: CallType.AUDIO
                val callerUid = obj.optString("callerUid").takeIf { it.isNotBlank() } ?: return null
                val calleeUid = obj.optString("calleeUid").takeIf { it.isNotBlank() } ?: return null
                val iceObj = obj.optJSONObject("ice")
                val ice = iceObj?.let {
                    val cand = it.optString("candidate")
                    if (cand.isBlank()) null
                    else RtcIcePayload(
                        sdpMid = it.optString("sdpMid", ""),
                        sdpMLineIndex = it.optInt("sdpMLineIndex", 0),
                        candidate = cand
                    )
                }
                RtcSignalPacket(
                    callId = callId,
                    kind = kind,
                    callType = callType,
                    callerUid = callerUid,
                    callerName = obj.optString("callerName", "RYSAL"),
                    calleeUid = calleeUid,
                    calleeName = obj.optString("calleeName", "RYSAL"),
                    sdp = obj.optString("sdp").takeIf { it.isNotBlank() },
                    ice = ice,
                    tsMs = obj.optLong("tsMs", 0L),
                    isIceRestart = obj.optBoolean("iceRestart", false)
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

fun isRtcSignalMessage(msg: ChatMessage): Boolean =
    msg.type == "SYSTEM" &&
        (msg.attachmentName == RTC_SIGNAL_ATTACHMENT_NAME || msg.attachmentMime == RTC_SIGNAL_MIME)

data class RysalIceEndpoint(
    val urls: List<String>,
    val username: String = "",
    val credential: String = ""
)

data class RysalIceConfig(
    val endpoints: List<RysalIceEndpoint>,
    val hasTurnRelay: Boolean
) {
    val summaryLabel: String
        get() = if (hasTurnRelay) "STUN + TURN" else "STUN P2P"

    companion object {
        val DEFAULT_STUN_URLS = listOf(
            "stun:stun.l.google.com:19302",
            "stun:stun1.l.google.com:19302",
            "stun:stun2.l.google.com:19302"
        )

        fun build(
            turnUrl: String = "",
            turnUsername: String = "",
            turnCredential: String = ""
        ): RysalIceConfig {
            val list = mutableListOf<RysalIceEndpoint>()
            list.add(RysalIceEndpoint(urls = DEFAULT_STUN_URLS))
            val cleanTurn = turnUrl.trim()
            val hasTurn = cleanTurn.startsWith("turn:", ignoreCase = true) ||
                cleanTurn.startsWith("turns:", ignoreCase = true)
            if (hasTurn) {
                list.add(
                    RysalIceEndpoint(
                        urls = listOf(cleanTurn),
                        username = turnUsername.trim(),
                        credential = turnCredential.trim()
                    )
                )
            }
            return RysalIceConfig(endpoints = list, hasTurnRelay = hasTurn)
        }
    }
}

data class IceProbeResult(
    val inProgress: Boolean = false,
    val hostCount: Int = 0,
    val srflxCount: Int = 0,
    val relayCount: Int = 0,
    val durationMs: Long = 0L,
    val modeLabel: String = "STUN P2P",
    val error: String? = null,
    val completedAtMs: Long = 0L
)

enum class CallPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    CONNECTED,
    ENDED,
    FAILED
}

data class CallNetworkStats(
    val rttMs: Int = 0,
    val candidateType: String = "",
    val qualityLabel: String = "جاري القياس...",
    val qualityLevel: Int = 2 // 0=poor, 1=fair, 2=good, 3=excellent
)

data class ActiveCallUiState(
    val phase: CallPhase = CallPhase.IDLE,
    val callId: String = "",
    val conversationId: String = "",
    val peerUid: String = "",
    val peerName: String = "",
    val callType: CallType = CallType.AUDIO,
    val isCaller: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraEnabled: Boolean = true,
    val isReconnecting: Boolean = false,
    val durationSec: Long = 0L,
    val iceModeLabel: String = "STUN P2P",
    val hasTurnRelay: Boolean = false,
    val statusText: String = "",
    val errorDetail: String? = null,
    val networkStats: CallNetworkStats = CallNetworkStats(),
    val videoQuality: com.example.data.model.CallVideoQuality = com.example.data.model.CallVideoQuality.AUTO,
    val virtualBackdrop: com.example.data.model.VirtualBackdrop = com.example.data.model.VirtualBackdrop.NONE,
    val noiseSuppressionEnabled: Boolean = true
)
