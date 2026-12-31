package com.example.data.firebase

import android.util.Log
import com.example.data.calls.isRtcSignalMessage
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.MessageStatus
import com.example.data.model.PrivacyLevel
import com.example.data.model.UserProfile
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

const val PRESENCE_ATTACHMENT_NAME = "rysal_presence"
const val PRESENCE_MIME = "application/rysal-presence+json"
const val PRESENCE_TEXT_MARKER = "PRESENCE"
const val PRESENCE_STALE_MS = 90_000L

data class PresencePacket(
    val uid: String,
    val online: Boolean,
    val lastSeenMs: Long,
    val privacy: String = PrivacyLevel.FRIENDS.name
) {
    val isHiddenByPrivacy: Boolean
        get() = privacy == PrivacyLevel.NOBODY.name

    fun isActivelyOnline(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isHiddenByPrivacy || !online) return false
        val age = nowMs - lastSeenMs
        return age in -30_000L..PRESENCE_STALE_MS
    }

    fun toJson(): String {
        val obj = JSONObject()
        obj.put("v", 1)
        obj.put("uid", uid)
        obj.put("privacy", privacy)
        if (isHiddenByPrivacy) {
            obj.put("online", false)
            obj.put("lastSeenMs", 0L)
        } else {
            obj.put("online", online)
            obj.put("lastSeenMs", lastSeenMs)
        }
        return obj.toString()
    }

    companion object {
        fun fromJson(raw: String?): PresencePacket? {
            if (raw.isNullOrBlank()) return null
            return try {
                val obj = JSONObject(raw)
                val uid = obj.optString("uid").takeIf { it.isNotBlank() } ?: return null
                val privacy = obj.optString("privacy", PrivacyLevel.FRIENDS.name)
                PresencePacket(
                    uid = uid,
                    online = if (privacy == PrivacyLevel.NOBODY.name) false else obj.optBoolean("online", false),
                    lastSeenMs = if (privacy == PrivacyLevel.NOBODY.name) 0L else obj.optLong("lastSeenMs", 0L),
                    privacy = privacy
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

fun isPresenceMessage(msg: ChatMessage): Boolean =
    msg.type == "SYSTEM" &&
        (msg.attachmentName == PRESENCE_ATTACHMENT_NAME || msg.attachmentMime == PRESENCE_MIME)

fun isHiddenSystemMessage(msg: ChatMessage): Boolean =
    isRtcSignalMessage(msg) || isPresenceMessage(msg)

fun formatLastSeenLabel(
    packet: PresencePacket?,
    isArabic: Boolean,
    nowMs: Long = System.currentTimeMillis()
): String? {
    if (packet == null || packet.isHiddenByPrivacy) return null
    if (packet.isActivelyOnline(nowMs)) {
        return if (isArabic) "متصل الآن" else "online"
    }
    if (packet.lastSeenMs <= 0L) return null

    val seenCal = Calendar.getInstance().apply { timeInMillis = packet.lastSeenMs }
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val timeLocale = if (isArabic) Locale("ar") else Locale.getDefault()
    val timeFmt = if (isArabic) {
        val rawTime = SimpleDateFormat("hh:mm", timeLocale).format(Date(packet.lastSeenMs))
        val period = if (seenCal.get(Calendar.HOUR_OF_DAY) < 12) "صباحًا" else "مساءً"
        "$rawTime $period"
    } else {
        SimpleDateFormat("hh:mm a", timeLocale).format(Date(packet.lastSeenMs))
    }

    val sameYear = seenCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
    val sameDay = sameYear && seenCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        add(Calendar.DAY_OF_YEAR, -1)
    }
    val isYesterday = seenCal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
        seenCal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR)

    return when {
        sameDay -> if (isArabic) "آخر ظهور اليوم الساعة $timeFmt" else "last seen today at $timeFmt"
        isYesterday -> if (isArabic) "آخر ظهور أمس الساعة $timeFmt" else "last seen yesterday at $timeFmt"
        else -> {
            val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(packet.lastSeenMs))
            if (isArabic) "آخر ظهور $dateFmt الساعة $timeFmt" else "last seen $dateFmt at $timeFmt"
        }
    }
}

/**
 * Member-isolated real-time Presence & Delivery Receipt coordinator.
 * - Publishes real online/lastSeen beacons ONLY inside /conversations/{dmId}/messages/presence_{uid}
 *   (strict member isolation, zero firestore.rules changes, zero leakage if privacy == NOBODY).
 * - Automatically sends real DELIVERED acks (2 grey ticks) when any non-system message
 *   arrives on the recipient's device, even while the user is on another tab!
 */
class RysalPresenceManager(
    private val db: FirebaseFirestore,
    private val repo: RysalRepository,
    private val scope: CoroutineScope,
    private val currentUid: String
) {
    private val tag = "RysalPresence"
    private val listeners = mutableMapOf<String, ListenerRegistration>()
    private val activeDms = mutableMapOf<String, List<String>>()
    private val _peerPresence = MutableStateFlow<Map<String, PresencePacket>>(emptyMap())
    val peerPresence: StateFlow<Map<String, PresencePacket>> = _peerPresence.asStateFlow()

    @Volatile
    private var openConversationId: String? = null

    fun setOpenConversation(convId: String?) {
        openConversationId = convId
    }

    fun syncConversations(conversations: List<Conversation>, myProfile: UserProfile, isOnline: Boolean) {
        val topConvs = conversations
            .filter { currentUid in it.memberUids }
            .take(15)
        val validIds = topConvs.map { it.id }.toSet()

        (listeners.keys - validIds).forEach { id ->
            listeners.remove(id)?.remove()
            activeDms.remove(id)
        }

        topConvs.forEach { conv ->
            if (conv.conversationType == ConversationType.DIRECT) {
                val isNew = conv.id !in activeDms
                activeDms[conv.id] = conv.memberUids
                if (isNew && isOnline) {
                    publishPresenceToConversation(conv.id, conv.memberUids, myProfile, true)
                }
            }
            if (conv.id !in listeners) {
                attachListener(conv.id)
            }
        }
    }

    private fun attachListener(convId: String) {
        val reg = db.collection("conversations").document(convId)
            .collection("messages")
            .whereArrayContains("memberUids", currentUid)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) {
                    if (err != null) Log.w(tag, "Listener error on $convId: ${err.message}")
                    return@addSnapshotListener
                }
                val undeliveredIncoming = mutableListOf<ChatMessage>()
                snap.documentChanges.forEach { change ->
                    val msg = change.document.toObject(ChatMessage::class.java)
                    if (isPresenceMessage(msg)) {
                        if (msg.senderUid != currentUid) {
                            val packet = PresencePacket.fromJson(msg.mediaInlineData) ?: return@forEach
                            _peerPresence.update { cur -> cur + (packet.uid to packet) }
                        }
                        return@forEach
                    }
                    if (isRtcSignalMessage(msg)) return@forEach

                    // Real-time DELIVERED ack for ALL message types (TEXT, VOICE, IMAGE, VIDEO, FILE)
                    if (msg.senderUid != currentUid &&
                        !msg.deletedForAll &&
                        currentUid !in msg.deliveredToUids &&
                        openConversationId != convId &&
                        msg.status != MessageStatus.READ.name
                    ) {
                        undeliveredIncoming.add(msg)
                    }
                }
                if (undeliveredIncoming.isNotEmpty()) {
                    scope.launch {
                        repo.markMessagesDeliveredAndRead(convId, undeliveredIncoming, markRead = false)
                    }
                }
            }
        listeners[convId] = reg
    }

    fun broadcastPresence(myProfile: UserProfile, online: Boolean) {
        scope.launch {
            repo.updatePresence(online)
            val snapshot = activeDms.toMap()
            snapshot.forEach { (convId, members) ->
                publishPresenceToConversation(convId, members, myProfile, online)
            }
        }
    }

    private fun publishPresenceToConversation(
        convId: String,
        memberUids: List<String>,
        myProfile: UserProfile,
        online: Boolean
    ) {
        val docId = "presence_${currentUid}"
        val packet = PresencePacket(
            uid = currentUid,
            online = online,
            lastSeenMs = System.currentTimeMillis(),
            privacy = myProfile.privacyLastSeen
        )
        val ref = db.collection("conversations").document(convId)
            .collection("messages").document(docId)
        scope.launch {
            try {
                // First try lightweight update (only mediaInlineData + updatedAt per firestore.rules)
                ref.update(
                    mapOf(
                        "mediaInlineData" to packet.toJson(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (_: Exception) {
                try {
                    ref.set(
                        mapOf(
                            "conversationId" to convId,
                            "senderUid" to currentUid,
                            "senderName" to myProfile.displayName.take(60).ifBlank { "RYSAL" },
                            "memberUids" to memberUids.distinct(),
                            "text" to PRESENCE_TEXT_MARKER,
                            "type" to "SYSTEM",
                            "status" to "SENT",
                            "forwarded" to false,
                            "edited" to false,
                            "pinned" to false,
                            "deletedForAll" to false,
                            "deletedForUids" to emptyList<String>(),
                            "deliveredToUids" to emptyList<String>(),
                            "readByUids" to emptyList<String>(),
                            "attachmentName" to PRESENCE_ATTACHMENT_NAME,
                            "attachmentMime" to PRESENCE_MIME,
                            "mediaInlineData" to packet.toJson(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (e: Exception) {
                    Log.w(tag, "Presence beacon write skipped on $convId: ${e.message}")
                }
            }
        }
    }

    fun dispose() {
        listeners.values.forEach { it.remove() }
        listeners.clear()
        activeDms.clear()
    }
}
