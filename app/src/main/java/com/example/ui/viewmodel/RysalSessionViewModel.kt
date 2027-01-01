package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.RysalRepository
import com.example.data.firebase.RysalSocialRepository
import com.example.data.firebase.extractFirestoreErrorMessage
import com.example.data.local.PendingOutgoingEntity
import com.example.data.model.AppRelease
import com.example.data.model.CallLog
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.ContactEntry
import com.example.data.model.ContactRelation
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.MessageType
import com.example.data.model.OwnerLock
import com.example.data.model.PrivacyLevel
import com.example.data.model.StarredMessageItem
import com.example.data.model.Story
import com.example.data.model.SystemConfig
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserSession
import com.example.data.model.UsernameIndex
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

import com.example.data.firebase.RysalPhase2Repository
import com.example.data.firebase.RysalPhase4Repository
import com.example.data.firebase.UserChatPrefsDoc
import com.example.data.local.MessageReminderEntity
import com.example.data.model.CallScheduleStatus
import com.example.data.model.ChatCustomization
import com.example.data.model.ChatLastReadMarker
import com.example.data.model.GroupJoinRequest
import com.example.data.model.GroupPoll
import com.example.data.model.GroupTopic
import com.example.data.security.GroupAntiSpamEngine

class RysalSessionViewModel(
    val repo: RysalRepository,
    val socialRepo: RysalSocialRepository,
    val currentUserId: String,
    val appVersionCode: Long = 1L,
    val phase2Repo: RysalPhase2Repository? = null,
    val phase4Repo: RysalPhase4Repository? = null
) : ViewModel() {

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage = _toastMessage.asSharedFlow()

    // Phase 4: Per-user synced chat preferences (customization + last-read divider)
    val chatPrefs: StateFlow<Map<String, UserChatPrefsDoc>> = (phase4Repo?.observeAllChatPrefs(currentUserId)
        ?: kotlinx.coroutines.flow.flowOf(emptyMap()))
        .catch { emit(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    // Phase 4: Local Room + AlarmManager message reminders
    val reminders: StateFlow<List<MessageReminderEntity>> = (phase4Repo?.observeAllReminders()
        ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerLockState: StateFlow<UiState<OwnerLock?>> = repo.observeOwnerLock()
        .map<OwnerLock?, UiState<OwnerLock?>> { UiState.Success(it) }
        .catch { emit(unwrapError(it, "owner_lock")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val userProfileState: StateFlow<UiState<UserProfile?>> = repo.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { emit(unwrapError(it, "profile")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val systemConfig: StateFlow<SystemConfig?> = repo.observeSystemConfig()
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private var lastKnownConversations: List<Conversation> = emptyList()
    val conversations: StateFlow<List<Conversation>> = repo.observeConversations(currentUserId)
        .map { list ->
            lastKnownConversations = list
            list
        }
        .catch { e ->
            if (isPureCancellation(e)) throw e
            Log.w("RysalVM", "conversations error", e)
            if (lastKnownConversations.isNotEmpty()) {
                emit(lastKnownConversations)
            } else {
                val cached = repo.getCachedConversations().map { c ->
                    Conversation(
                        id = c.id,
                        type = c.type,
                        memberUids = listOf(currentUserId),
                        title = c.title,
                        lastMessageText = c.lastMessageText,
                        lastMessageType = c.lastMessageType,
                        lastMessageAt = if (c.lastMessageAtMs > 0L) com.google.firebase.Timestamp(java.util.Date(c.lastMessageAtMs)) else null,
                        pinnedBy = if (c.pinned) listOf(currentUserId) else emptyList(),
                        archivedBy = if (c.archived) listOf(currentUserId) else emptyList(),
                        mutedBy = if (c.muted) listOf(currentUserId) else emptyList(),
                        unreadCounts = mapOf(currentUserId to c.unreadCount.toLong())
                    )
                }
                emit(cached)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val contacts: StateFlow<List<ContactEntry>> = repo.observeContacts(currentUserId)
        .catch { e ->
            if (isPureCancellation(e)) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val friendRequests: StateFlow<List<FriendRequest>> = repo.observeFriendRequests(currentUserId)
        .catch { e ->
            if (isPureCancellation(e)) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val stories: StateFlow<List<Story>> = socialRepo.observeStories(currentUserId)
        .catch { e ->
            if (isPureCancellation(e)) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val callLogs: StateFlow<List<CallLog>> = socialRepo.observeCalls(currentUserId)
        .catch { e ->
            if (isPureCancellation(e)) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeReleases: StateFlow<List<AppRelease>> = socialRepo.observeActiveReleases()
        .catch { e ->
            if (isPureCancellation(e)) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val sessions: StateFlow<List<UserSession>> = repo.observeSessions(currentUserId)
        .catch { e ->
            if (isPureCancellation(e)) throw e
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val totalUnreadCount: StateFlow<Long> = conversations
        .map { list -> list.sumOf { it.unreadCountFor(currentUserId) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L)

    @OptIn(ExperimentalCoroutinesApi::class)
    val starredMessages: StateFlow<List<StarredMessageItem>> = conversations
        .flatMapLatest { convs -> repo.observeStarredMessages(currentUserId, convs) }
        .catch { e ->
            if (isPureCancellation(e)) throw e
            Log.w("RysalVM", "starredMessages error", e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val drafts: StateFlow<Map<String, String>> = (phase2Repo?.observeAllDrafts() ?: kotlinx.coroutines.flow.flowOf(emptyMap()))
        .catch { emit(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    private val _busyFriendActionIds = MutableStateFlow<Set<String>>(emptySet())
    val busyFriendActionIds: StateFlow<Set<String>> = _busyFriendActionIds.asStateFlow()

    // Search state (EXACT @username ONLY)
    private val _searchLoading = MutableStateFlow(false)
    val searchLoading = _searchLoading.asStateFlow()

    private val _searchResult = MutableStateFlow<UsernameIndex?>(null)
    val searchResult = _searchResult.asStateFlow()

    private val _searchMessage = MutableStateFlow<String?>(null)
    val searchMessage = _searchMessage.asStateFlow()

    private val _onboardingBusy = MutableStateFlow(false)
    val onboardingBusy = _onboardingBusy.asStateFlow()

    private val _onboardingError = MutableStateFlow<String?>(null)
    val onboardingError = _onboardingError.asStateFlow()

    fun notify(msg: String) {
        _toastMessage.tryEmit(msg)
    }

    fun registerCurrentSession(sessionId: String) {
        viewModelScope.launch {
            repo.registerSession(sessionId, appVersionCode)
            repo.updatePresence(true)
            repo.flushAllPendingMessages()
        }
    }

    fun flushPendingQueue() {
        viewModelScope.launch {
            val count = repo.flushAllPendingMessages()
            if (count > 0) notify("تم إرسال $count رسالة محفوظة محليًا")
        }
    }

    fun completeOnboarding(
        username: String,
        displayName: String,
        bio: String
    ) {
        viewModelScope.launch {
            _onboardingBusy.value = true
            _onboardingError.value = null
            val res = repo.completeOnboarding(
                rawUsername = username,
                displayName = displayName,
                bio = bio,
                appVersionCode = appVersionCode
            )
            _onboardingBusy.value = false
            res.onFailure {
                _onboardingError.value = extractFirestoreErrorMessage(it, "تعذّر إنشاء الحساب")
            }.onSuccess { role ->
                notify(
                    if (role.name == "OWNER")
                        "تم تأسيس حسابك وتأمين صلاحية المالك. التسجيل العام ما زال مغلقًا حتى تفتحه من الإعدادات."
                    else
                        "مرحبًا بك في RYSAL"
                )
            }
        }
    }

    private var searchJob: Job? = null
    private val searchSeq = AtomicInteger(0)

    fun searchExactUsername(raw: String) {
        searchJob?.cancel()
        val seq = searchSeq.incrementAndGet()
        searchJob = viewModelScope.launch {
            _searchLoading.value = true
            _searchMessage.value = null
            _searchResult.value = null
            val res = repo.findUserByExactUsername(raw)
            if (searchSeq.get() != seq) return@launch
            _searchLoading.value = false
            res.onFailure {
                _searchMessage.value = it.localizedMessage ?: "خطأ في البحث"
            }.onSuccess { found ->
                if (found == null) {
                    _searchMessage.value = "لا يوجد حساب مطابق تمامًا لاسم المستخدم هذا."
                } else {
                    _searchResult.value = found
                }
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        searchSeq.incrementAndGet()
        _searchLoading.value = false
        _searchResult.value = null
        _searchMessage.value = null
    }

    fun sendFriendRequest(me: UserProfile, target: UsernameIndex) {
        val actionKey = "send_${target.uid}"
        if (actionKey in _busyFriendActionIds.value) return
        viewModelScope.launch {
            _busyFriendActionIds.update { it + actionKey }
            try {
                repo.sendFriendRequest(me, target)
                    .onSuccess { notify("تم إرسال طلب الصداقة إلى @${target.username}") }
                    .onFailure { notify(extractFirestoreErrorMessage(it, "تعذر إرسال الطلب")) }
            } finally {
                _busyFriendActionIds.update { it - actionKey }
            }
        }
    }

    fun cancelFriendRequest(request: FriendRequest) {
        val actionKey = "req_${request.id}"
        if (actionKey in _busyFriendActionIds.value) return
        viewModelScope.launch {
            _busyFriendActionIds.update { it + actionKey }
            try {
                repo.cancelFriendRequest(request)
                    .onSuccess { notify("تم إلغاء طلب الصداقة إلى @${request.toUsername}") }
                    .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر إلغاء الطلب")) }
            } finally {
                _busyFriendActionIds.update { it - actionKey }
            }
        }
    }

    fun respondRequest(request: FriendRequest, accept: Boolean) {
        val actionKey = "req_${request.id}"
        if (actionKey in _busyFriendActionIds.value) return
        viewModelScope.launch {
            _busyFriendActionIds.update { it + actionKey }
            try {
                repo.respondToFriendRequest(request, accept)
                    .onSuccess { notify(if (accept) "تمت إضافة @${request.fromUsername}" else "تم رفض الطلب") }
                    .onFailure { notify(extractFirestoreErrorMessage(it, "فشل تحديث الطلب")) }
            } finally {
                _busyFriendActionIds.update { it - actionKey }
            }
        }
    }

    fun toggleBlock(contact: ContactEntry) {
        viewModelScope.launch {
            val next = if (contact.relationEnum == ContactRelation.BLOCKED) ContactRelation.FRIEND else ContactRelation.BLOCKED
            repo.setContactRelation(contact, next)
                .onSuccess { notify(if (next == ContactRelation.BLOCKED) "تم حظر @${contact.friendUsername}" else "تم إلغاء الحظر") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "فشل التحديث")) }
        }
    }

    fun unfriend(contact: ContactEntry) {
        val actionKey = "unfriend_${contact.friendUid}"
        if (actionKey in _busyFriendActionIds.value) return
        viewModelScope.launch {
            _busyFriendActionIds.update { it + actionKey }
            try {
                repo.removeContact(contact.friendUid)
                    .onSuccess { notify("تم إلغاء الصداقة") }
                    .onFailure { notify(extractFirestoreErrorMessage(it, "فشل الحذف")) }
            } finally {
                _busyFriendActionIds.update { it - actionKey }
            }
        }
    }

    fun openDirectChat(me: UserProfile, friend: ContactEntry, onOpened: (Conversation) -> Unit) {
        viewModelScope.launch {
            repo.getOrCreateDirectConversation(me, friend)
                .onSuccess(onOpened)
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر فتح المحادثة")) }
        }
    }

    fun createGroup(
        me: UserProfile,
        title: String,
        description: String,
        selectedFriends: List<ContactEntry>,
        onCreated: (Conversation) -> Unit
    ) {
        viewModelScope.launch {
            repo.createGroup(me, title, description, selectedFriends)
                .onSuccess {
                    notify("تم إنشاء المجموعة بنجاح")
                    onCreated(it)
                }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر إنشاء المجموعة")) }
        }
    }

    fun toggleConvFlag(conv: Conversation, field: String) {
        viewModelScope.launch { repo.toggleConversationFlag(conv, field) }
    }

    fun observeMessages(convId: String) = repo.observeMessages(convId, currentUserId)
    fun observePending(convId: String) = repo.observePendingForConversation(convId)

    fun sendMessage(
        conv: Conversation,
        me: UserProfile,
        text: String,
        type: MessageType = MessageType.TEXT,
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false,
        mediaInlineData: String? = null,
        voiceDurationSec: Long? = null,
        waveform: List<Int>? = null,
        attachmentName: String? = null,
        attachmentMime: String? = null,
        attachmentSizeBytes: Long? = null,
        topicId: String? = null,
        isAnnouncement: Boolean = false
    ) {
        viewModelScope.launch {
            // Group automatic anti-spam & suspicious link flood guard
            if (conv.conversationType == com.example.data.model.ConversationType.GROUP &&
                conv.permAntiSpamEnabled &&
                me.uid !in conv.adminUids &&
                type == MessageType.TEXT &&
                !forwarded
            ) {
                val spam = GroupAntiSpamEngine.check(conv.id, text)
                if (spam.isSpam) {
                    phase2Repo?.recordViolation(conv, me.displayName, spam.reason, text.take(150))
                    notify("تم إيقاف الرسالة مؤقتًا: ${spam.reason}")
                    return@launch
                }
            }
            val res = repo.enqueueAndSendMessage(
                conv = conv,
                me = me,
                text = text,
                type = type,
                replyTo = replyTo,
                forwarded = forwarded,
                mediaInlineData = mediaInlineData,
                voiceDurationSec = voiceDurationSec,
                waveform = waveform,
                attachmentName = attachmentName,
                attachmentMime = attachmentMime,
                attachmentSizeBytes = attachmentSizeBytes,
                topicId = topicId,
                isAnnouncement = isAnnouncement
            )
            res.onFailure { err ->
                if (err is IllegalArgumentException) {
                    notify(err.message ?: "تعذّر التحقق من المرفق قبل الإرسال")
                } else {
                    notify("تم حفظ الرسالة محليًا — اضغط إعادة المحاولة أو انتظر عودة الإنترنت")
                }
            }.onSuccess {
                phase2Repo?.clearDraft(conv.id)
            }
        }
    }

    fun sendMessageWithId(
        messageId: String,
        conv: Conversation,
        me: UserProfile,
        text: String,
        type: MessageType,
        mediaInlineData: String? = null,
        voiceDurationSec: Long? = null,
        waveform: List<Int>? = null,
        attachmentName: String? = null,
        attachmentMime: String? = null,
        attachmentSizeBytes: Long? = null,
        topicId: String? = null
    ) {
        viewModelScope.launch {
            val res = repo.enqueueAndSendMessage(
                conv = conv,
                me = me,
                text = text,
                type = type,
                mediaInlineData = mediaInlineData,
                voiceDurationSec = voiceDurationSec,
                waveform = waveform,
                attachmentName = attachmentName,
                attachmentMime = attachmentMime,
                attachmentSizeBytes = attachmentSizeBytes,
                existingMessageId = messageId,
                topicId = topicId
            )
            res.onFailure { err ->
                if (err is IllegalArgumentException) {
                    notify(err.message ?: "تعذّر التحقق من المرفق قبل الإرسال")
                } else {
                    notify("تم حفظ المرفق محليًا — اضغط إعادة المحاولة أو انتظر عودة الإنترنت")
                }
            }.onSuccess {
                phase2Repo?.clearDraft(conv.id)
            }
        }
    }

    fun retryPending(pending: PendingOutgoingEntity) {
        viewModelScope.launch {
            repo.flushPendingMessage(pending)
                .onSuccess { notify("تم إرسال الرسالة بنجاح") }
                .onFailure { notify("ما زال الاتصال غير متاح — الرسالة محفوظة ولن تتكرر") }
        }
    }

    fun markDeliveredAndRead(convId: String, msgs: List<ChatMessage>) {
        viewModelScope.launch {
            repo.markMessagesDeliveredAndRead(convId, msgs, markRead = true)
        }
    }

    fun resetUnreadCount(convId: String) {
        viewModelScope.launch {
            repo.resetUnreadCount(convId)
        }
    }

    fun toggleStarMessage(convId: String, msg: ChatMessage) {
        viewModelScope.launch {
            repo.toggleStarMessage(convId, msg)
                .onSuccess { starred ->
                    notify(if (starred) "تم تمييز الرسالة بنجمة" else "تم إلغاء تمييز الرسالة")
                }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر تحديث النجمة")) }
        }
    }

    fun editMessage(convId: String, msgId: String, newText: String) {
        viewModelScope.launch {
            repo.editMessage(convId, msgId, newText)
                .onSuccess { notify("تم تعديل الرسالة") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر التعديل")) }
        }
    }

    fun deleteForAll(convId: String, msgId: String) {
        viewModelScope.launch {
            repo.deleteMessageForAll(convId, msgId)
                .onSuccess { notify("تم حذف الرسالة من الطرفين") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر الحذف")) }
        }
    }

    fun deleteForMe(convId: String, msg: ChatMessage) {
        viewModelScope.launch { repo.deleteMessageForMe(convId, msg) }
    }

    fun togglePinMessage(convId: String, msg: ChatMessage) {
        viewModelScope.launch { repo.togglePinMessage(convId, msg) }
    }

    fun setTyping(convId: String, typing: Boolean) {
        viewModelScope.launch { repo.updateTyping(convId, typing) }
    }

    fun updateProfile(
        displayName: String,
        bio: String,
        username: String,
        avatarInline: String? = null,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repo.updateProfile(displayName, bio, username, avatarInline)
            result.onSuccess {
                notify("تم تحديث الملف الشخصي")
            }.onFailure {
                notify(extractFirestoreErrorMessage(it, "تعذّر التحديث"))
            }
            onComplete(result.isSuccess)
        }
    }

    suspend fun changeUsername(rawNewUsername: String): Result<String> {
        val result = repo.changeUsername(rawNewUsername)
        result.onSuccess { cleanNew ->
            notify("تم تغيير اسم المستخدم إلى @$cleanNew")
        }
        return result
    }

    fun updatePrivacy(lastSeen: PrivacyLevel, photo: PrivacyLevel, stories: PrivacyLevel) {
        viewModelScope.launch {
            repo.updatePrivacy(lastSeen, photo, stories)
                .onSuccess { notify("تم حفظ إعدادات الخصوصية") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر الحفظ")) }
        }
    }

    fun revokeOtherSessions(currentSessionId: String) {
        viewModelScope.launch {
            repo.revokeOtherSessions(currentSessionId)
                .onSuccess { count -> notify("تم إنهاء $count جلسة أخرى") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "فشل إنهاء الجلسات")) }
        }
    }

    fun revokeSingleSession(sessionId: String) {
        viewModelScope.launch {
            repo.revokeSession(sessionId)
                .onSuccess { notify("تم تسجيل الخروج من الجهاز المحدد") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر إنهاء الجلسة")) }
        }
    }

    // --- PHASE 2 ACTIONS ---

    fun toggleReaction(convId: String, msg: ChatMessage, myDisplayName: String, emoji: String) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.toggleMessageReaction(convId, msg, myDisplayName, emoji)
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر حفظ التفاعل")) }
        }
    }

    fun editMessageWithHistory(convId: String, msg: ChatMessage, newText: String) {
        val p2 = phase2Repo
        viewModelScope.launch {
            val res = if (p2 != null) p2.editMessageWithHistory(convId, msg, newText)
            else repo.editMessage(convId, msg.id, newText)
            res.onSuccess { notify("تم تعديل الرسالة وحفظ النسخة السابقة") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر التعديل")) }
        }
    }

    fun setDisappearingTimer(convId: String, ttlSec: Long) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.setDisappearingTimer(convId, ttlSec)
                .onSuccess {
                    val label = when (ttlSec) {
                        3600L -> "ساعة واحدة"
                        86400L -> "24 ساعة"
                        604800L -> "7 أيام"
                        2592000L -> "30 يومًا"
                        else -> "معطلة"
                    }
                    notify("تم تحديث الرسائل المؤقتة: $label")
                }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر تغيير إعداد الاختفاء")) }
        }
    }

    fun updateAdvancedPrivacy(
        lastSeen: PrivacyLevel,
        lastSeenAllowUids: List<String>,
        photo: PrivacyLevel,
        photoAllowUids: List<String>,
        stories: PrivacyLevel,
        storiesAllowUids: List<String>,
        messages: PrivacyLevel,
        groups: PrivacyLevel,
        showEditHistory: Boolean
    ) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.updateAdvancedPrivacy(
                lastSeen, lastSeenAllowUids, photo, photoAllowUids, stories, storiesAllowUids, messages, groups, showEditHistory
            ).onSuccess { notify("تم حفظ إعدادات الخصوصية المتقدمة") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر حفظ الخصوصية")) }
        }
    }

    fun saveDraft(convId: String, text: String) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch { p2.saveDraft(convId, text) }
    }

    fun proposeCallSchedule(conv: Conversation, me: UserProfile, scheduledAtMs: Long, type: CallType, note: String) {
        val p2 = phase2Repo ?: return
        val peer = conv.memberUids.firstOrNull { it != me.uid } ?: return
        viewModelScope.launch {
            p2.proposeCallSchedule(conv, me.displayName, peer, scheduledAtMs, type, note)
                .onSuccess { notify("تم إرسال اقتراح موعد المكالمة") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر جدولة المكالمة")) }
        }
    }

    fun respondCallSchedule(convId: String, scheduleId: String, status: CallScheduleStatus) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.respondCallSchedule(convId, scheduleId, status)
                .onSuccess {
                    val label = when (status) {
                        CallScheduleStatus.CONFIRMED -> "تم تأكيد موعد المكالمة"
                        CallScheduleStatus.DECLINED -> "تم رفض الموعد"
                        else -> "تم تحديث الموعد"
                    }
                    notify(label)
                }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر تحديث الموعد")) }
        }
    }

    fun createGroupTopic(conv: Conversation, me: UserProfile, title: String) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.createTopic(conv, title, me.displayName)
                .onSuccess { notify("تم إنشاء القسم: $title") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر إنشاء القسم")) }
        }
    }

    fun deleteGroupTopic(conv: Conversation, me: UserProfile, topic: GroupTopic) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.deleteTopic(conv, topic, me.displayName)
                .onSuccess { notify("تم حذف القسم") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر حذف القسم")) }
        }
    }

    fun createGroupPoll(
        conv: Conversation,
        me: UserProfile,
        question: String,
        options: List<String>,
        allowMultiple: Boolean,
        hideResultsUntilClosed: Boolean
    ) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.createPoll(conv, me.displayName, question, options, allowMultiple, hideResultsUntilClosed)
                .onSuccess { notify("تم نشر الاستطلاع") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر نشر الاستطلاع")) }
        }
    }

    fun voteGroupPoll(convId: String, poll: GroupPoll, me: UserProfile, optionIndex: Int) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.votePoll(convId, poll, me.displayName, optionIndex)
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر تسجيل التصويت")) }
        }
    }

    fun closeGroupPoll(conv: Conversation, poll: GroupPoll, me: UserProfile) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.closePoll(conv, poll, me.displayName)
                .onSuccess { notify("تم إغلاق الاستطلاع وعرض النتائج") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر الإغلاق")) }
        }
    }

    fun updateGroupPermissions(
        conv: Conversation,
        me: UserProfile,
        membersCanSend: Boolean,
        membersCanEditInfo: Boolean,
        membersCanAddMembers: Boolean,
        requireJoinApproval: Boolean,
        antiSpamEnabled: Boolean
    ) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.updateGroupPermissions(
                conv, me.displayName, membersCanSend, membersCanEditInfo, membersCanAddMembers, requireJoinApproval, antiSpamEnabled
            ).onSuccess { notify("تم تحديث صلاحيات المجموعة") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر حفظ الصلاحيات")) }
        }
    }

    fun setGroupAnnouncement(conv: Conversation, me: UserProfile, text: String) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.setGroupAnnouncement(conv, me.displayName, text)
                .onSuccess { notify("تم تحديث الإعلان المثبت") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر تحديث الإعلان")) }
        }
    }

    fun setGroupMemberAdmin(conv: Conversation, me: UserProfile, targetUid: String, makeAdmin: Boolean) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.setGroupMemberAdmin(conv, me.displayName, targetUid, makeAdmin)
                .onSuccess { notify(if (makeAdmin) "تمت الترقية لمشرف" else "تمت إزالة الإشراف") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "فشل تحديث الدور")) }
        }
    }

    fun kickGroupMember(conv: Conversation, me: UserProfile, targetUid: String) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.kickGroupMember(conv, me.displayName, targetUid)
                .onSuccess { notify("تم إزالة العضو") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّرت الإزالة")) }
        }
    }

    fun approveJoinRequest(conv: Conversation, req: GroupJoinRequest, me: UserProfile) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.approveJoinRequest(conv, req, me.displayName)
                .onSuccess { notify("تمت الموافقة على @${req.requesterUsername}") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "فشلت الموافقة")) }
        }
    }

    fun rejectJoinRequest(conv: Conversation, req: GroupJoinRequest, me: UserProfile) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.rejectJoinRequest(conv, req, me.displayName)
                .onSuccess { notify("تم رفض طلب الانضمام") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "فشل الرفض")) }
        }
    }

    fun markViolationReviewed(convId: String, violationId: String) {
        val p2 = phase2Repo ?: return
        viewModelScope.launch {
            p2.markViolationReviewed(convId, violationId)
                .onSuccess { notify("تمت مراجعة المخالفة") }
        }
    }

    fun postStory(me: UserProfile, caption: String, mediaInlineData: String?, bgHex: String, hiddenUids: List<String>) {
        viewModelScope.launch {
            val friendUids = contacts.value.filter { it.relationEnum == ContactRelation.FRIEND }.map { it.friendUid }
            socialRepo.postStory(me, caption, mediaInlineData, bgHex, friendUids, hiddenUids)
                .onSuccess { notify("تم نشر القصة لمدة 24 ساعة") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر نشر القصة")) }
        }
    }

    fun markStoryViewed(story: Story) {
        viewModelScope.launch { socialRepo.markStoryViewed(story) }
    }

    fun archiveStory(storyId: String, archived: Boolean) {
        viewModelScope.launch {
            socialRepo.archiveStory(storyId, archived)
                .onSuccess { notify(if (archived) "تمت أرشفة القصة" else "تمت استعادة القصة") }
        }
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch {
            socialRepo.deleteStory(storyId).onSuccess { notify("تم حذف القصة") }
        }
    }

    fun logCallAttempt(me: UserProfile, peerUid: String, peerName: String, type: CallType) {
        viewModelScope.launch {
            socialRepo.logCallAttempt(me, peerUid, peerName, type)
        }
    }

    fun submitReport(targetUid: String, targetUsername: String, reason: String, details: String) {
        viewModelScope.launch {
            socialRepo.submitReport(targetUid, targetUsername, reason, details)
                .onSuccess { notify("تم إرسال البلاغ لمراجعة المالك") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر إرسال البلاغ")) }
        }
    }

    fun updateGroupInfo(conv: Conversation, title: String, description: String) {
        viewModelScope.launch {
            repo.updateGroupInfo(conv, title, description)
                .onSuccess { notify("تم تحديث بيانات المجموعة") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "فشل التحديث")) }
        }
    }

    fun leaveGroup(conv: Conversation, onLeft: () -> Unit) {
        viewModelScope.launch {
            repo.leaveGroup(conv)
                .onSuccess { notify("غادرت المجموعة"); onLeft() }
                .onFailure { notify(extractFirestoreErrorMessage(it, "فشل المغادرة")) }
        }
    }

    fun deleteGroup(conv: Conversation, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repo.deleteGroup(conv)
                .onSuccess { notify("تم حذف المجموعة"); onDeleted() }
                .onFailure { notify(extractFirestoreErrorMessage(it, "فشل الحذف")) }
        }
    }

    // Phase 4: Message of the Day
    fun setMessageOfTheDay(conv: Conversation, text: String, authorName: String) {
        val p4 = phase4Repo ?: return
        viewModelScope.launch {
            p4.setMessageOfTheDay(conv, text, authorName)
                .onSuccess {
                    if (text.isBlank()) notify("تم حذف رسالة اليوم")
                    else notify("تم تحديث رسالة اليوم")
                }
                .onFailure { notify(extractFirestoreErrorMessage(it, "فشل تحديث رسالة اليوم")) }
        }
    }

    // Phase 4: Chat Customization
    fun saveChatCustomization(conversationId: String, customization: ChatCustomization) {
        val p4 = phase4Repo ?: return
        viewModelScope.launch {
            p4.saveChatCustomization(conversationId, customization)
                .onSuccess { notify("تم حفظ تخصيص المحادثة") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّر حفظ التخصيص")) }
        }
    }

    fun resetChatCustomization(conversationId: String) {
        val p4 = phase4Repo ?: return
        viewModelScope.launch {
            p4.resetChatCustomization(conversationId)
                .onSuccess { notify("تمت استعادة النمط الافتراضي") }
                .onFailure { notify(extractFirestoreErrorMessage(it, "تعذّرت الاستعادة")) }
        }
    }

    // Phase 4: Last Read Marker
    fun saveLastReadMarker(conversationId: String, marker: ChatLastReadMarker) {
        val p4 = phase4Repo ?: return
        viewModelScope.launch {
            p4.saveLastReadMarker(conversationId, marker)
        }
    }

    // Phase 4: Reminders
    fun upsertReminder(
        context: android.content.Context,
        id: String? = null,
        conversationId: String,
        conversationTitle: String,
        messageId: String,
        messageSnippet: String,
        note: String,
        triggerAtMs: Long
    ) {
        val p4 = phase4Repo ?: return
        viewModelScope.launch {
            p4.upsertReminder(context, id, conversationId, conversationTitle, messageId, messageSnippet, note, triggerAtMs)
                .onSuccess { (_, scheduled) ->
                    if (scheduled) notify("تم جدولة التذكير بنجاح")
                    else notify("تم حفظ التذكير محليًا")
                }
                .onFailure { notify("تعذّر حفظ التذكير") }
        }
    }

    fun deleteReminder(context: android.content.Context, reminderId: String) {
        val p4 = phase4Repo ?: return
        viewModelScope.launch {
            p4.deleteReminder(context, reminderId)
                .onSuccess { notify("تم حذف التذكير") }
                .onFailure { notify("تعذّر حذف التذكير") }
        }
    }

    private fun isPureCancellation(error: Throwable): Boolean {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        return fsError == null && error is CancellationException
    }

    private fun unwrapError(error: Throwable, tag: String): UiState.Error {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        Log.w("RysalVM", "Error in $tag", fsError ?: error)
        return UiState.Error(extractFirestoreErrorMessage(fsError ?: error, "حدث خطأ غير متوقع"))
    }
}
