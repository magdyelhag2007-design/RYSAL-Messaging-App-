package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole { OWNER, USER }
enum class AccountStatus { ACTIVE, SUSPENDED, BANNED }
enum class PrivacyLevel { EVERYONE, FRIENDS, SPECIFIC, NOBODY }
enum class CallVideoQuality { AUTO, LOW_240P, MEDIUM_480P, HD_720P }
enum class VirtualBackdrop { NONE, BLUR, DARK, EMERALD }
enum class CallScheduleStatus { PENDING, CONFIRMED, DECLINED, CANCELLED }
enum class FriendRequestStatus { PENDING, ACCEPTED, REJECTED, CANCELLED }
enum class ContactRelation { FRIEND, BLOCKED }
enum class ConversationType { DIRECT, GROUP }
enum class MessageType { TEXT, VOICE, IMAGE, VIDEO, FILE, SYSTEM }
enum class MessageStatus { SENDING, SENT, DELIVERED, READ, FAILED }
enum class CallType { AUDIO, VIDEO }
enum class CallLogStatus { MISSED, CANCELLED, SIGNALING_READY, UNAVAILABLE }
enum class ReportStatus { OPEN, REVIEWING, RESOLVED, DISMISSED }
enum class AuditResult { SUCCESS, DENIED, FAILURE }
enum class OwnerMetricType {
    USER_JOIN,
    CONVERSATION_CREATE,
    GROUP_CREATE,
    MESSAGE_SENT,
    VOICE_SENT,
    MEDIA_SENT,
    FILE_SENT,
    STORY_POST,
    SEND_ERROR
}

@Keep
@IgnoreExtraProperties
data class OwnerLock(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerUsername: String = "",
    val registrationOpen: Boolean = false,
    @ServerTimestamp val establishedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemConfig(
    @DocumentId val id: String = "",
    val maintenanceMode: Boolean = false,
    val maxFileSizeMb: Long = 25L,
    val announcement: String = "",
    val minSupportedVersionCode: Long = 1L,
    val latestVersionCode: Long = 1L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VerifiedRegistry(
    @DocumentId val id: String = "",
    val verifiedUids: List<String> = emptyList(),
    val verifiedUsernames: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UsernameIndex(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarInline: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserAvatar(
    @DocumentId val id: String = "",
    val uid: String = "",
    val imageBase64: String = "",
    val revision: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarInline: String? = null,
    val role: String = UserRole.USER.name,
    val accountStatus: String = AccountStatus.ACTIVE.name,
    val privacyLastSeen: String = PrivacyLevel.FRIENDS.name,
    val privacyLastSeenAllowUids: List<String> = emptyList(),
    val privacyPhoto: String = PrivacyLevel.EVERYONE.name,
    val privacyPhotoAllowUids: List<String> = emptyList(),
    val privacyStories: String = PrivacyLevel.FRIENDS.name,
    val privacyStoriesAllowUids: List<String> = emptyList(),
    val privacyMessages: String = PrivacyLevel.EVERYONE.name,
    val privacyGroups: String = PrivacyLevel.EVERYONE.name,
    val showEditHistory: Boolean = true,
    val online: Boolean = false,
    val appVersionCode: Long = 1L,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val userRole: UserRole
        get() = enumValues<UserRole>().firstOrNull { it.name == role } ?: UserRole.USER

    val statusEnum: AccountStatus
        get() = enumValues<AccountStatus>().firstOrNull { it.name == accountStatus } ?: AccountStatus.ACTIVE
}

@Keep
@IgnoreExtraProperties
data class PrivateAccount(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val emailVerified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserSession(
    @DocumentId val id: String = "",
    val uid: String = "",
    val deviceName: String = "",
    val platform: String = "Android",
    val appVersionCode: Long = 1L,
    val revoked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val lastActiveAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val fromUsername: String = "",
    val fromDisplayName: String = "",
    val toUsername: String = "",
    val toDisplayName: String = "",
    val status: String = FriendRequestStatus.PENDING.name,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: FriendRequestStatus
        get() = enumValues<FriendRequestStatus>().firstOrNull { it.name == status } ?: FriendRequestStatus.PENDING
}

@Keep
@IgnoreExtraProperties
data class ContactEntry(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val friendUid: String = "",
    val friendUsername: String = "",
    val friendDisplayName: String = "",
    val relation: String = ContactRelation.FRIEND.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val relationEnum: ContactRelation
        get() = enumValues<ContactRelation>().firstOrNull { it.name == relation } ?: ContactRelation.FRIEND
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val type: String = ConversationType.DIRECT.name,
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val ownerUid: String = "",
    val title: String = "",
    val description: String = "",
    val inviteCode: String = "",
    val participantNames: Map<String, String> = emptyMap(),
    val participantUsernames: Map<String, String> = emptyMap(),
    val lastMessageText: String = "",
    val lastMessageType: String = MessageType.TEXT.name,
    val lastMessageSenderUid: String = "",
    val lastMessageId: String? = null,
    val unreadCounts: Map<String, Long> = emptyMap(),
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val pinnedMessageId: String? = null,
    val typingUid: String? = null,
    @ServerTimestamp val typingUpdatedAt: Timestamp? = null,
    val archivedBy: List<String> = emptyList(),
    val mutedBy: List<String> = emptyList(),
    val pinnedBy: List<String> = emptyList(),
    val disappearingTtlSec: Long = 0L,
    val permMembersCanSend: Boolean = true,
    val permMembersCanEditInfo: Boolean = false,
    val permMembersCanAddMembers: Boolean = true,
    val permRequireJoinApproval: Boolean = false,
    val permAntiSpamEnabled: Boolean = true,
    val topicList: List<String> = emptyList(),
    val announcementText: String = "",
    // Phase 4: Message of the Day (separate from pinned messages and group announcements)
    val motdText: String = "",
    val motdAuthorUid: String = "",
    val motdAuthorName: String = "",
    @ServerTimestamp val motdUpdatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val conversationType: ConversationType
        get() = enumValues<ConversationType>().firstOrNull { it.name == type } ?: ConversationType.DIRECT

    fun displayTitle(currentUid: String): String {
        if (conversationType == ConversationType.GROUP && title.isNotBlank()) return title
        val peerUid = memberUids.firstOrNull { it != currentUid } ?: currentUid
        return participantNames[peerUid]?.takeIf { it.isNotBlank() }
            ?: participantUsernames[peerUid]?.let { "@$it" }
            ?: title.ifBlank { "RYSAL" }
    }

    fun peerUsername(currentUid: String): String {
        val peerUid = memberUids.firstOrNull { it != currentUid } ?: return ""
        return participantUsernames[peerUid].orEmpty()
    }

    fun unreadCountFor(uid: String): Long =
        (unreadCounts[uid] ?: 0L).coerceAtLeast(0L)

    fun isPeerTypingActive(
        currentUid: String,
        nowMs: Long = System.currentTimeMillis(),
        maxStaleMs: Long = 15_000L
    ): Boolean {
        val typist = typingUid?.trim().orEmpty()
        if (typist.isEmpty() || typist == currentUid) return false
        val tsMs = typingUpdatedAt?.toDate()?.time ?: return false
        val ageMs = nowMs - tsMs
        return ageMs in -5_000L..maxStaleMs
    }
}

fun sortMessagesChronologically(messages: List<ChatMessage>): List<ChatMessage> =
    messages.sortedWith(
        compareBy<ChatMessage> { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            .thenBy { it.id }
    )

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val text: String = "",
    val type: String = MessageType.TEXT.name,
    val status: String = MessageStatus.SENT.name,
    val replyToId: String? = null,
    val replyToText: String? = null,
    val replyToSender: String? = null,
    val forwarded: Boolean = false,
    val edited: Boolean = false,
    val pinned: Boolean = false,
    val deletedForAll: Boolean = false,
    val deletedForUids: List<String> = emptyList(),
    val deliveredToUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val attachmentSizeBytes: Long? = null,
    val attachmentUrl: String? = null,
    val mediaInlineData: String? = null,
    val voiceDurationSec: Long? = null,
    val waveform: List<Long>? = null,
    val expiresAtMs: Long? = null,
    val editHistory: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val reactionNames: Map<String, String> = emptyMap(),
    val starredBy: Map<String, Boolean> = emptyMap(),
    val topicId: String? = null,
    val isAnnouncement: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val messageType: MessageType
        get() = enumValues<MessageType>().firstOrNull { it.name == type } ?: MessageType.TEXT

    val statusEnum: MessageStatus
        get() = enumValues<MessageStatus>().firstOrNull { it.name == status } ?: MessageStatus.SENT

    fun isStarredBy(uid: String): Boolean = uid.isNotBlank() && starredBy[uid] == true
}

data class StarredMessageItem(
    val conversationId: String,
    val conversationTitle: String,
    val isGroup: Boolean,
    val message: ChatMessage
)

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorUsername: String = "",
    val authorDisplayName: String = "",
    val caption: String = "",
    val mediaType: String = "TEXT",
    val mediaInlineData: String? = null,
    val bgColorHex: String = "#0B2E26",
    val allowedUids: List<String> = emptyList(),
    val hiddenFromUids: List<String> = emptyList(),
    val viewerUids: List<String> = emptyList(),
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAtMs: Long = 0L
) {
    /**
     * Prefers server-trusted createdAt + 24h so a tampered/skewed device clock
     * cannot keep expired stories alive or expire valid ones prematurely.
     */
    fun effectiveExpiresAtMs(ttlMs: Long = 24L * 60L * 60L * 1000L): Long {
        val serverCreatedMs = createdAt?.toDate()?.time
        return if (serverCreatedMs != null && serverCreatedMs > 0L) serverCreatedMs + ttlMs else expiresAtMs
    }

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val exp = effectiveExpiresAtMs()
        return exp > 0L && nowMs >= exp
    }

    fun remainingMs(nowMs: Long = System.currentTimeMillis()): Long =
        (effectiveExpiresAtMs() - nowMs).coerceAtLeast(0L)
}

@Keep
@IgnoreExtraProperties
data class CallLog(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val calleeUid: String = "",
    val callerName: String = "",
    val calleeName: String = "",
    val callType: String = CallType.AUDIO.name,
    val status: String = CallLogStatus.UNAVAILABLE.name,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReportItem(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val targetUid: String = "",
    val targetUsername: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = ReportStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppRelease(
    @DocumentId val id: String = "",
    val versionCode: Long = 1L,
    val versionName: String = "1.0",
    val changelog: String = "",
    val downloadUrl: String = "",
    val sha256: String = "",
    val mandatory: Boolean = false,
    val active: Boolean = true,
    val publishedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val action: String = "",
    val targetId: String = "",
    val result: String = AuditResult.SUCCESS.name,
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OwnerMetric(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val metricType: String = OwnerMetricType.MESSAGE_SENT.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class OwnerDashboardStats(
    val totalUsers: Int = 0,
    val activeUsers: Int = 0,
    val newToday: Int = 0,
    val newWeek: Int = 0,
    val newMonth: Int = 0,
    val totalConversations: Int = 0,
    val totalGroups: Int = 0,
    val totalMessages: Int = 0,
    val totalVoice: Int = 0,
    val totalMedia: Int = 0,
    val totalFiles: Int = 0,
    val totalStories: Int = 0,
    val sendErrors: Int = 0,
    val openReports: Int = 0,
    val totalReleases: Int = 0
)

@Keep
@IgnoreExtraProperties
data class GroupTopic(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val title: String = "",
    val icon: String = "chat",
    val createdByUid: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupPoll(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val question: String = "",
    val options: List<String> = emptyList(),
    val allowMultiple: Boolean = false,
    val hideResultsUntilClosed: Boolean = false,
    val closed: Boolean = false,
    val votesByUid: Map<String, List<Long>> = emptyMap(),
    val voterNames: Map<String, String> = emptyMap(),
    val createdByUid: String = "",
    val createdByName: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupAdminLog(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val details: String = "",
    val adminUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupViolation(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val userUid: String = "",
    val userName: String = "",
    val reason: String = "",
    val snippet: String = "",
    val reviewed: Boolean = false,
    val adminUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupJoinRequest(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val requesterUid: String = "",
    val requesterUsername: String = "",
    val requesterName: String = "",
    val status: String = "PENDING",
    val adminUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSchedule(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val proposerUid: String = "",
    val proposerName: String = "",
    val peerUid: String = "",
    val scheduledAtMs: Long = 0L,
    val callType: String = CallType.AUDIO.name,
    val note: String = "",
    val status: String = CallScheduleStatus.PENDING.name,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: CallScheduleStatus
        get() = enumValues<CallScheduleStatus>().firstOrNull { it.name == status } ?: CallScheduleStatus.PENDING
}

fun normalizeUsername(raw: String): String =
    raw.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9_]"), "")

fun isValidUsernameFormat(raw: String): Boolean {
    val clean = raw.trim().removePrefix("@").lowercase()
    return clean.length in 3..24 && clean.matches(Regex("^[a-z0-9_]+$"))
}

fun directConversationId(uidA: String, uidB: String): String {
    val pair = listOf(uidA, uidB).sorted()
    return "dm_${pair[0]}_${pair[1]}"
}

fun formatUnreadBadge(count: Long): String = when {
    count <= 0L -> ""
    count > 99L -> "99+"
    else -> count.toString()
}
