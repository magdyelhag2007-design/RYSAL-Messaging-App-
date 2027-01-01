package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forward
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.LocalAppStrings
import com.example.data.firebase.PeerDirectoryState
import com.example.data.local.AppPreferences
import com.example.data.media.FileOpenOutcome
import com.example.data.media.MediaDeviceHelper
import com.example.data.media.MediaHelper
import com.example.data.media.MediaValidation
import com.example.data.media.PickedFileInfo
import com.example.data.media.PreparedImage
import com.example.data.media.RecordedVoiceNote
import com.example.data.media.VideoMetadata
import com.example.data.media.VoiceNoteManager
import com.example.data.media.VoiceStopError
import com.example.data.media.VoiceStopResult
import com.example.data.model.CallScheduleStatus
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.MessageType
import com.example.data.model.UserProfile
import com.example.data.security.SecurityGuard
import com.example.ui.components.CallScheduleDialog
import com.example.ui.components.ChatDateHeaderPill
import com.example.ui.components.ChatMediaHubDialog
import com.example.ui.components.CreatePollDialog
import com.example.ui.components.CreateTopicDialog
import com.example.ui.components.DisappearingTimerDialog
import com.example.ui.components.EditHistoryDialog
import com.example.ui.components.FilePreviewSendDialog
import com.example.ui.components.FullEmojiPickerDialog
import com.example.RysalApplication
import com.example.data.model.ChatCustomization
import com.example.data.model.ChatFeedbackHelper
import com.example.data.model.ChatLastReadMarker
import com.example.data.model.ChatSearchFilter
import com.example.data.model.LastReadDividerHelper
import com.example.data.model.filterMessagesAdvanced
import com.example.ui.components.ChatCustomizationDialog
import com.example.ui.components.MessageOfTheDayBanner
import com.example.ui.components.MessageOfTheDayEditorDialog
import com.example.ui.components.MessageReminderEditorDialog
import com.example.ui.components.RysalAdvancedSearchBar
import com.example.ui.components.UnreadDividerPill
import com.example.ui.components.UpcomingRemindersDialog
import com.example.ui.components.GroupAnnouncementBanner
import com.example.ui.components.GroupAnnouncementEditorDialog
import com.example.ui.components.GroupManagementDialog
import com.example.ui.components.ImagePreviewSendDialog
import com.example.ui.components.VideoPlayerDialog
import com.example.ui.components.VideoPreviewSendDialog
import com.example.ui.components.ZoomableImageViewerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import com.example.ui.components.GroupPollCard
import com.example.ui.components.GroupTopicsBar
import com.example.ui.components.LuxuryAvatar
import com.example.ui.components.MessageBubbleItem
import com.example.ui.components.MuteDurationDialog
import com.example.ui.components.OriginalOwnerLabel
import com.example.ui.components.PendingMessageBubble
import com.example.ui.components.PinnedMessagesDialog
import com.example.ui.components.ReactionDetailsDialog
import com.example.ui.components.RysalSearchBar
import com.example.ui.components.SecurityWarningDialog
import com.example.ui.components.VerifiedBlueTick
import com.example.ui.components.formatDateHeader
import com.example.ui.components.formatVoiceDuration
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.LocalRysalColors
import com.example.ui.viewmodel.RysalSessionViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatRoomScreen(
    vm: RysalSessionViewModel,
    me: UserProfile,
    conversation: Conversation,
    allConversations: List<Conversation>,
    onStartCall: (peerUid: String, peerName: String, type: CallType) -> Unit,
    onBack: () -> Unit,
    peerPresence: com.example.data.firebase.PresencePacket? = null,
    peerDir: PeerDirectoryState = PeerDirectoryState(),
    prefs: AppPreferences = AppPreferences(),
    onSetChatMuteUntil: ((Long?) -> Unit)? = null,
    onSetChatToneUri: ((String?) -> Unit)? = null,
    initialScrollToMessageId: String? = null
) {
    var selectedMessageIds by remember { mutableStateOf(setOf<String>()) }
    val selectionMode = selectedMessageIds.isNotEmpty()
    BackHandler {
        if (selectionMode) selectedMessageIds = emptySet() else onBack()
    }

    val strings = LocalAppStrings.current
    val rysal = LocalRysalColors.current
    val context = LocalContext.current
    val localView = LocalView.current
    val voiceManager = remember(context) { VoiceNoteManager(context) }
    val playingId by voiceManager.playingMessageId.collectAsStateWithLifecycle()
    val speed by voiceManager.playbackSpeed.collectAsStateWithLifecycle()
    val playbackPositionMs by voiceManager.playbackPositionMs.collectAsStateWithLifecycle()
    val playbackDurationMs by voiceManager.playbackDurationMs.collectAsStateWithLifecycle()
    val playbackError by voiceManager.playbackError.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(playingId) {
        while (playingId != null) {
            voiceManager.updatePlaybackProgress()
            delay(200L)
        }
    }

    LaunchedEffect(playbackError) {
        when (playbackError) {
            "empty", "corrupt" -> vm.notify(if (strings.isArabic) "تعذّر تشغيل الملف الصوتي أو أنه تالف." else "Audio file is corrupt or unreadable.")
            "missing" -> vm.notify(if (strings.isArabic) "بيانات الصوت غير متاحة على هذا الجهاز (تتطلب Firebase Storage)." else "Audio data unavailable on this device (requires Firebase Storage).")
        }
        if (playbackError != null) voiceManager.clearPlaybackError()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                voiceManager.stopPlayback()
                voiceManager.cancelRecording()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            voiceManager.releaseAll()
            vm.setTyping(conversation.id, false)
        }
    }

    val messagesFlow = remember(conversation.id) { vm.observeMessages(conversation.id) }
    val pendingFlow = remember(conversation.id) { vm.observePending(conversation.id) }
    val messages by messagesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val pendingQueue by pendingFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val isGroup = conversation.conversationType == ConversationType.GROUP
    val isGroupAdmin = isGroup && (me.uid in conversation.adminUids || me.uid == conversation.ownerUid)
    val coroutineScope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    // Phase 2 real-time flows
    val p2 = vm.phase2Repo
    val callSchedules by remember(conversation.id, p2) {
        p2?.observeCallSchedules(conversation.id, me.uid) ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val topics by remember(conversation.id, isGroup, p2) {
        if (isGroup && p2 != null) p2.observeTopics(conversation.id, me.uid) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val polls by remember(conversation.id, isGroup, p2) {
        if (isGroup && p2 != null) p2.observePolls(conversation.id, me.uid) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val joinRequests by remember(conversation.id, isGroupAdmin, p2) {
        if (isGroupAdmin && p2 != null) p2.observeJoinRequests(conversation.id, me.uid) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val adminLogs by remember(conversation.id, isGroupAdmin, p2) {
        if (isGroupAdmin && p2 != null) p2.observeAdminLogs(conversation.id, me.uid) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val violations by remember(conversation.id, isGroupAdmin, p2) {
        if (isGroupAdmin && p2 != null) p2.observeViolations(conversation.id, me.uid) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedTopicId by remember(conversation.id) { mutableStateOf<String?>(null) }

    val visibleMessages = remember(messages, me.uid) {
        messages.filter { me.uid !in it.deletedForUids }
    }

    val app = context.applicationContext as? RysalApplication
    val allChatPrefs by vm.chatPrefs.collectAsStateWithLifecycle()
    val userChatPref = allChatPrefs[conversation.id]
    val chatCustomization = remember(userChatPref, prefs.chatCustomizations, conversation.id) {
        userChatPref?.customization ?: ChatCustomization.decode(prefs.chatCustomizations[conversation.id])
    }
    val chatWallpaperPreset = chatCustomization.wallpaper
    val chatBubblePreset = chatCustomization.bubble

    val userMarker = remember(userChatPref, prefs.lastReadMarkers, conversation.id) {
        userChatPref?.lastReadMarker ?: ChatLastReadMarker.decode(prefs.lastReadMarkers[conversation.id])
    }
    val dividerTargetId = remember(visibleMessages, userMarker, me.uid) {
        LastReadDividerHelper.firstUnreadMessageId(visibleMessages, userMarker, me.uid)
    }

    LaunchedEffect(visibleMessages.size) {
        val lastIncoming = visibleMessages.lastOrNull { it.senderUid != me.uid && !it.deletedForAll }
        if (lastIncoming != null) {
            val marker = ChatLastReadMarker(
                messageId = lastIncoming.id,
                lastReadAtMs = lastIncoming.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            )
            vm.saveLastReadMarker(conversation.id, marker)
            coroutineScope.launch { app?.preferencesManager?.setLastReadMarkerRaw(conversation.id, marker.encode()) }
        }
    }

    var searchOpen by remember { mutableStateOf(false) }
    var advSearchFilter by remember { mutableStateOf(ChatSearchFilter()) }
    val filteredMessages = remember(visibleMessages, advSearchFilter, selectedTopicId) {
        val topicFiltered = if (selectedTopicId == null) visibleMessages else visibleMessages.filter { it.topicId == selectedTopicId }
        filterMessagesAdvanced(topicFiltered, advSearchFilter, me.uid)
    }

    var showCustomizationDialog by remember { mutableStateOf(false) }
    var showMotdDialog by remember { mutableStateOf(false) }
    var reminderTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showUpcomingRemindersDialog by remember { mutableStateOf(false) }
    val canEditMotd = !isGroup || isGroupAdmin

    val pinnedMessages = remember(visibleMessages) { visibleMessages.filter { it.pinned && !it.deletedForAll } }
    val pinnedMessage = pinnedMessages.lastOrNull()
    val listState = rememberLazyListState()

    var input by remember(conversation.id) { mutableStateOf("") }
    var pendingScrollToId by remember(conversation.id, initialScrollToMessageId) {
        mutableStateOf(initialScrollToMessageId)
    }
    LaunchedEffect(conversation.id) {
        vm.resetUnreadCount(conversation.id)
        val draft = p2?.loadDraft(conversation.id).orEmpty()
        if (draft.isNotBlank() && input.isBlank()) {
            input = draft
        }
    }

    LaunchedEffect(visibleMessages.size, pendingScrollToId) {
        vm.markDeliveredAndRead(conversation.id, visibleMessages)
        val targetId = pendingScrollToId
        if (!targetId.isNullOrBlank()) {
            val idx = filteredMessages.indexOfFirst { it.id == targetId }
            if (idx >= 0) {
                listState.animateScrollToItem(idx)
                pendingScrollToId = null
                return@LaunchedEffect
            }
        }
        if (pendingScrollToId == null && visibleMessages.isNotEmpty() && !advSearchFilter.isActive) {
            listState.animateScrollToItem((filteredMessages.size + pendingQueue.size - 1).coerceAtLeast(0))
        }
    }

    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var editTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var viewingImageBase64 by remember { mutableStateOf<String?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var pendingCallType by remember { mutableStateOf<CallType?>(null) }

    // Phase 2 dialog states
    var reactionDetailMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var emojiPickerMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var editHistoryMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var showPinnedDialog by remember { mutableStateOf(false) }
    var showMediaHub by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showMuteDialog by remember { mutableStateOf(false) }
    var showCallScheduleDialog by remember { mutableStateOf(false) }
    var showCreateTopicDialog by remember { mutableStateOf(false) }
    var showCreatePollDialog by remember { mutableStateOf(false) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showGroupAdminDialog by remember { mutableStateOf(false) }
    var securityWarning by remember { mutableStateOf<Triple<String, String, String?>?>(null) }
    var pendingRiskyFile by remember { mutableStateOf<Triple<String, String, Long>?>(null) }

    val tonePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data ?: return@rememberLauncherForActivityResult
        val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        onSetChatToneUri?.invoke(pickedUri?.toString())
        vm.notify(if (pickedUri != null) "تم حفظ نغمة المحادثة المخصصة" else "تمت العودة للنغمة الافتراضية")
    }

    val callPermsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val cType = pendingCallType
        pendingCallType = null
        val audioOk = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val videoOk = cType != CallType.VIDEO ||
            result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val peer = conversation.memberUids.firstOrNull { it != me.uid }
        if (cType != null && peer != null && audioOk && videoOk) {
            onStartCall(peer, conversation.displayTitle(me.uid), cType)
        } else {
            vm.notify("يرجى السماح بصلاحية الميكروفون والكاميرا لإجراء المكالمات")
        }
    }

    val launchPeerCall: (CallType) -> Unit = { type ->
        if (conversation.conversationType != ConversationType.DIRECT) {
            vm.notify("المكالمات المباشرة متاحة حاليًا في المحادثات الفردية")
        } else {
            val peer = conversation.memberUids.firstOrNull { it != me.uid }
            if (peer != null) {
                val needAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                val needCam = type == CallType.VIDEO && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                if (needAudio || needCam) {
                    pendingCallType = type
                    val req = buildList {
                        if (needAudio) add(Manifest.permission.RECORD_AUDIO)
                        if (needCam) add(Manifest.permission.CAMERA)
                    }.toTypedArray()
                    callPermsLauncher.launch(req)
                } else {
                    onStartCall(peer, conversation.displayTitle(me.uid), type)
                }
            }
        }
    }

    // Voice note recording & Phase 3 media preview state
    var recording by remember { mutableStateOf(false) }
    var recordSec by remember { mutableIntStateOf(0) }
    var liveAmp by remember { mutableIntStateOf(20) }
    var previewVoice by remember { mutableStateOf<RecordedVoiceNote?>(null) }
    var previewImage by remember { mutableStateOf<PreparedImage?>(null) }
    var previewVideo by remember { mutableStateOf<Triple<Uri, PickedFileInfo, VideoMetadata>?>(null) }
    var previewFile by remember { mutableStateOf<Pair<Uri, PickedFileInfo>?>(null) }
    var playingVideo by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var processingMedia by remember { mutableStateOf(false) }

    LaunchedEffect(recording) {
        if (recording) {
            recordSec = 0
            while (recording) {
                liveAmp = voiceManager.sampleAmplitude()
                delay(1000L)
                recordSec++
                if (recordSec >= MediaValidation.MAX_VOICE_DURATION_SEC.toInt()) {
                    recording = false
                    when (val res = voiceManager.stopRecordingDetailed()) {
                        is VoiceStopResult.Success -> {
                            previewVoice = res.note
                            if (res.note.exceedsInlineLimit) {
                                vm.notify(
                                    if (strings.isArabic)
                                        "التسجيل طويل ويتجاوز حد Firestore المباشر. لإرسال تسجيلات كبيرة يجب تفعيل Firebase Storage."
                                    else
                                        "Recording exceeds inline Firestore limit. Firebase Storage is required for large audio."
                                )
                            }
                        }
                        is VoiceStopResult.Failure -> vm.notify(
                            if (strings.isArabic) "تعذّر حفظ التسجيل الصوتي." else "Failed to save voice recording."
                        )
                    }
                }
            }
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (voiceManager.startRecording()) recording = true
            else vm.notify(if (strings.isArabic) "تعذر بدء الميكروفون" else "Could not start microphone")
        } else {
            vm.notify(if (strings.isArabic) "يرجى السماح بصلاحية الميكروفون لتسجيل الرسائل الصوتية" else "Microphone permission is required for voice notes")
        }
    }

    val prepareImageFromUri: (Uri, String) -> Unit = { uri, fallbackName ->
        coroutineScope.launch {
            processingMedia = true
            val useDataSaver = prefs.compressImagesForDataSaver || prefs.lowDataMode
            val prepared = withContext(Dispatchers.IO) {
                MediaDeviceHelper.prepareImageForInlineSend(
                    context = context,
                    uri = uri,
                    maxDim = if (useDataSaver) 480 else 1080,
                    originalName = fallbackName
                )
            }
            processingMedia = false
            if (prepared != null) {
                previewImage = prepared
            } else {
                vm.notify(
                    if (strings.isArabic) "تعذّر تجهيز الصورة أو أنها كبيرة جدًا للإرسال المباشر. اختر صورة أصغر."
                    else "Could not process photo or it is too large for inline send."
                )
            }
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null && file.exists() && file.length() > 0L) {
            val uri = runCatching { MediaDeviceHelper.getFileProviderUri(context, file) }.getOrNull()
            if (uri != null) {
                prepareImageFromUri(uri, "camera_${System.currentTimeMillis()}.jpg")
            } else {
                vm.notify(if (strings.isArabic) "تعذّر قراءة الصورة الملتقطة" else "Unable to read captured photo")
            }
        } else {
            runCatching { file?.delete() }
        }
    }

    val launchCameraCapture: () -> Unit = {
        runCatching {
            val file = MediaDeviceHelper.createCameraCaptureFile(context)
            val uri = MediaDeviceHelper.getFileProviderUri(context, file)
            pendingCameraFile = file
            cameraCaptureLauncher.launch(uri)
        }.onFailure {
            pendingCameraFile = null
            vm.notify(if (strings.isArabic) "تعذّر فتح الكاميرا على هذا الجهاز" else "Unable to launch camera on this device")
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCameraCapture()
        else vm.notify(if (strings.isArabic) "يرجى السماح بصلاحية الكاميرا لالتقاط الصور" else "Camera permission is required to capture photos")
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val useDataSaver = prefs.compressImagesForDataSaver || prefs.lowDataMode
            prepareImageFromUri(uri, if (useDataSaver) "image_saver.jpg" else "image_hd.jpg")
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                processingMedia = true
                val (info, meta) = withContext(Dispatchers.IO) {
                    MediaHelper.readFileInfo(context, uri) to MediaDeviceHelper.readVideoMetadata(context, uri)
                }
                processingMedia = false
                val validation = MediaValidation.validateVideo(
                    fileName = info.name,
                    mimeType = info.mimeType,
                    sizeBytes = info.sizeBytes,
                    durationMs = meta.durationMs
                )
                if (!validation.allowed) {
                    vm.notify(validation.localizedError(strings.isArabic) ?: "Invalid video")
                } else {
                    previewVideo = Triple(uri, info, meta)
                }
            }
        }
    }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val info = MediaHelper.readFileInfo(context, uri)
            val validation = MediaValidation.validateAttachment(
                fileName = info.name,
                mimeType = info.mimeType,
                sizeBytes = info.sizeBytes
            )
            if (!validation.allowed) {
                if (validation.isDangerous) {
                    securityWarning = Triple(
                        if (strings.isArabic) "ملف محظور أمنيًا" else "Blocked unsafe file",
                        validation.localizedError(strings.isArabic).orEmpty(),
                        null
                    )
                } else {
                    vm.notify(validation.localizedError(strings.isArabic) ?: "Invalid file")
                }
            } else if (info.mimeType.startsWith("video/")) {
                coroutineScope.launch {
                    processingMedia = true
                    val meta = withContext(Dispatchers.IO) { MediaDeviceHelper.readVideoMetadata(context, uri) }
                    processingMedia = false
                    previewVideo = Triple(uri, info, meta)
                }
            } else {
                previewFile = uri to info
            }
        }
    }

    val wallpaperRes = if (rysal.isDark) R.drawable.img_chat_wallpaper_dark else R.drawable.img_chat_wallpaper_light
    val wallpaperPreview = if (LocalInspectionMode.current) painterResource(wallpaperRes) else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(chatWallpaperPreset.bgColor(rysal.isDark))
    ) {
        // Subtle Bespoke Wallpaper pattern tinted with calm accent
        AsyncImage(
            model = wallpaperRes,
            contentDescription = null,
            placeholder = wallpaperPreview,
            error = wallpaperPreview,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alpha = if (rysal.isDark) 0.18f else 0.28f
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(chatWallpaperPreset.patternAccent(rysal.isDark).copy(alpha = 0.05f))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // WhatsApp-style clean top header bar (or contextual Multi-Select Action Bar)
            if (selectionMode) {
                val selectedMsgs = remember(visibleMessages, selectedMessageIds) {
                    visibleMessages.filter { it.id in selectedMessageIds }
                }
                Surface(
                    color = rysal.accent,
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { selectedMessageIds = emptySet() },
                            modifier = Modifier.testTag("clear_selection_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Clear selection", tint = Color.White)
                        }
                        Text(
                            text = "${selectedMsgs.size}",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                        if (selectedMsgs.size == 1) {
                            val single = selectedMsgs.first()
                            IconButton(onClick = {
                                replyTarget = single; editTarget = null; selectedMessageIds = emptySet()
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = "Reply", tint = Color.White)
                            }
                            IconButton(onClick = {
                                vm.togglePinMessage(conversation.id, single); selectedMessageIds = emptySet()
                            }) {
                                Icon(Icons.Rounded.PushPin, contentDescription = "Pin", tint = Color.White)
                            }
                            IconButton(onClick = {
                                reminderTargetMessage = single; selectedMessageIds = emptySet()
                            }) {
                                Icon(Icons.Rounded.Alarm, contentDescription = "Remind", tint = Color.White)
                            }
                        }
                        if (selectedMsgs.isNotEmpty()) {
                            val allStarred = selectedMsgs.all { it.isStarredBy(me.uid) }
                            IconButton(
                                onClick = {
                                    selectedMsgs.forEach { m ->
                                        if (allStarred || !m.isStarredBy(me.uid)) {
                                            vm.toggleStarMessage(conversation.id, m)
                                        }
                                    }
                                    selectedMessageIds = emptySet()
                                },
                                modifier = Modifier.testTag("multiselect_star_button")
                            ) {
                                Icon(
                                    if (allStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = if (allStarred) strings.unstarMessage else strings.starMessage,
                                    tint = Color.White
                                )
                            }
                        }
                        IconButton(onClick = {
                            val combined = selectedMsgs.mapNotNull { it.text.takeIf(String::isNotBlank) }.joinToString("\n")
                            if (combined.isNotBlank()) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("RYSAL", combined))
                                vm.notify(if (strings.isArabic) "تم نسخ ${selectedMsgs.size} رسالة" else "Copied ${selectedMsgs.size}")
                            }
                            selectedMessageIds = emptySet()
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy selected", tint = Color.White)
                        }
                        if (selectedMsgs.isNotEmpty()) {
                            IconButton(onClick = {
                                forwardTarget = selectedMsgs.first()
                                selectedMessageIds = emptySet()
                            }) {
                                Icon(Icons.Rounded.Forward, contentDescription = "Forward", tint = Color.White)
                            }
                        }
                        IconButton(
                            onClick = {
                                selectedMsgs.forEach { vm.deleteForMe(conversation.id, it) }
                                vm.notify(if (strings.isArabic) "تم حذف ${selectedMsgs.size} رسالة" else "Deleted ${selectedMsgs.size}")
                                selectedMessageIds = emptySet()
                            },
                            modifier = Modifier.testTag("delete_selected_messages_button")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete selected", tint = Color.White)
                        }
                    }
                }
            } else {
                val chatHeaderBg = rysal.headerBarBg
                val chatHeaderFg = rysal.headerBarFg
                val chatHeaderSub = rysal.headerBarSub
                Surface(
                    color = chatHeaderBg,
                    shadowElevation = 2.dp
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = chatHeaderFg
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showInfoSheet = true }
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val headerPeerUid = remember(conversation.memberUids, me.uid) {
                                    if (conversation.conversationType == ConversationType.DIRECT) {
                                        conversation.memberUids.firstOrNull { it != me.uid }
                                    } else null
                                }
                                val headerPeerUname = remember(conversation.participantUsernames, peerDir.usernameByUid, me.uid, headerPeerUid) {
                                    if (conversation.conversationType == ConversationType.DIRECT) {
                                        peerDir.usernameFor(headerPeerUid, conversation.peerUsername(me.uid))
                                    } else ""
                                }
                                val headerTitle = peerDir.conversationTitle(conversation, me.uid)
                                val headerPeerIsOwner = headerPeerUid != null && peerDir.isOriginalOwner(headerPeerUid, headerPeerUname)
                                val headerPeerIsVer = headerPeerUid != null && peerDir.isVerified(headerPeerUid, headerPeerUname)
                                val isPeerOnlineAvatar = peerPresence?.isActivelyOnline() == true
                                LuxuryAvatar(
                                    name = headerTitle,
                                    size = 42.dp,
                                    online = isPeerOnlineAvatar,
                                    isOwnerBadge = headerPeerIsOwner,
                                    avatarBase64 = if (conversation.conversationType == ConversationType.DIRECT) peerDir.avatarFor(headerPeerUid, headerPeerUname) else null
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = headerTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp
                                            ),
                                            color = chatHeaderFg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (headerPeerIsVer) {
                                            VerifiedBlueTick(size = 15.dp)
                                        }
                                        if (headerPeerIsOwner) {
                                            OriginalOwnerLabel(
                                                label = if (strings.isArabic) "المالك الأصلي" else "Owner",
                                                onDarkHeader = true
                                            )
                                        }
                                    }
                                    val isPeerTyping = conversation.isPeerTypingActive(me.uid)
                                    val livePresenceLabel = remember(peerPresence, strings.isArabic) {
                                        com.example.data.firebase.formatLastSeenLabel(peerPresence, strings.isArabic)
                                    }
                                    val isPeerOnline = peerPresence?.isActivelyOnline() == true
                                    Text(
                                        text = when {
                                            isPeerTyping -> strings.typingNow
                                            conversation.conversationType == ConversationType.GROUP ->
                                                if (strings.isArabic) "${conversation.memberUids.size} أعضاء" else "${conversation.memberUids.size} members"
                                            livePresenceLabel != null -> livePresenceLabel
                                            else -> "@$headerPeerUname"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isPeerTyping || isPeerOnline) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (isPeerTyping || isPeerOnline) Color(0xFFB9F6CA) else chatHeaderSub,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { searchOpen = !searchOpen },
                                modifier = Modifier.testTag("chat_search_button")
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = "Search", tint = chatHeaderFg)
                            }
                            IconButton(
                                onClick = { launchPeerCall(CallType.VIDEO) },
                                modifier = Modifier.testTag("chat_video_call_button")
                            ) {
                                Icon(Icons.Rounded.Videocam, contentDescription = "Video Call", tint = chatHeaderFg)
                            }
                            IconButton(
                                onClick = { launchPeerCall(CallType.AUDIO) },
                                modifier = Modifier.testTag("chat_audio_call_button")
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = "Audio Call", tint = chatHeaderFg)
                            }
                            Box {
                                IconButton(
                                    onClick = { showMoreMenu = true },
                                    modifier = Modifier.testTag("chat_more_menu_button")
                                ) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = chatHeaderFg)
                                }
                            val isPinned = me.uid in conversation.pinnedBy
                            val isMuted = me.uid in conversation.mutedBy || prefs.isChatMutedNow(conversation.id)
                            val isArchived = me.uid in conversation.archivedBy
                            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Palette, null, tint = rysal.accent) },
                                    text = { Text(strings.customizeChat) },
                                    onClick = { showMoreMenu = false; showCustomizationDialog = true },
                                    modifier = Modifier.testTag("menu_customize_chat")
                                )
                                if (canEditMotd) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.WbSunny, null, tint = rysal.accent) },
                                        text = { Text(strings.motdTitle) },
                                        onClick = { showMoreMenu = false; showMotdDialog = true },
                                        modifier = Modifier.testTag("menu_motd")
                                    )
                                }
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Alarm, null, tint = rysal.accent) },
                                    text = { Text(strings.upcomingReminders) },
                                    onClick = { showMoreMenu = false; showUpcomingRemindersDialog = true },
                                    modifier = Modifier.testTag("menu_upcoming_reminders")
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.PermMedia, null, tint = rysal.accent) },
                                    text = { Text(if (strings.isArabic) "الوسائط والملفات والروابط" else "Media hub") },
                                    onClick = { showMoreMenu = false; showMediaHub = true }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Timer, null, tint = rysal.accent) },
                                    text = {
                                        Text(
                                            if (conversation.disappearingTtlSec > 0) (if (strings.isArabic) "الرسائل المؤقتة (مفعّلة)" else "Disappearing (On)")
                                            else (if (strings.isArabic) "الرسائل المؤقتة" else "Disappearing messages")
                                        )
                                    },
                                    onClick = { showMoreMenu = false; showDisappearingDialog = true }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Schedule, null, tint = rysal.accent) },
                                    text = { Text(if (strings.isArabic) "جدولة مكالمة" else "Schedule call") },
                                    onClick = { showMoreMenu = false; showCallScheduleDialog = true }
                                )
                                if (isGroup) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.AdminPanelSettings, null, tint = rysal.accent) },
                                        text = { Text(if (strings.isArabic) "إدارة المجموعة المتقدمة" else "Group admin") },
                                        onClick = { showMoreMenu = false; showGroupAdminDialog = true }
                                    )
                                }
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.MusicNote, null, tint = rysal.accent) },
                                    text = { Text(if (strings.isArabic) "نغمة إشعارات مخصصة" else "Custom tone") },
                                    onClick = {
                                        showMoreMenu = false
                                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                        }
                                        tonePickerLauncher.launch(intent)
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Info, null, tint = rysal.accent) },
                                    text = { Text(if (strings.isArabic) "معلومات المحادثة" else "Chat info") },
                                    onClick = { showMoreMenu = false; showInfoSheet = true }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.PushPin, null, tint = rysal.accent) },
                                    text = { Text(if (isPinned) (if (strings.isArabic) "إلغاء التثبيت" else "Unpin chat") else (if (strings.isArabic) "تثبيت المحادثة" else "Pin chat")) },
                                    onClick = { showMoreMenu = false; vm.toggleConvFlag(conversation, "pinnedBy") }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(if (isMuted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    },
                                    text = { Text(if (strings.isArabic) "كتم مؤقت / دائم" else "Mute options") },
                                    onClick = { showMoreMenu = false; showMuteDialog = true }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(if (isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    },
                                    text = { Text(if (isArchived) (if (strings.isArabic) "إخراج من الأرشيف" else "Unarchive") else (if (strings.isArabic) "أرشفة المحادثة" else "Archive chat")) },
                                    onClick = { showMoreMenu = false; vm.toggleConvFlag(conversation, "archivedBy") }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Report, null, tint = CrimsonDanger) },
                                    text = { Text(if (strings.isArabic) "إبلاغ" else "Report", color = CrimsonDanger) },
                                    onClick = { showMoreMenu = false; showReportDialog = true }
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = rysal.dividerSubtle)
                }
            }
            }

            // Phase 4: Expandable Advanced Search Bar inside Chat
            AnimatedVisibility(
                visible = searchOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                RysalAdvancedSearchBar(
                    filter = advSearchFilter,
                    matchCount = filteredMessages.size,
                    onFilterChange = { advSearchFilter = it },
                    onClose = {
                        searchOpen = false
                        advSearchFilter = ChatSearchFilter()
                    }
                )
            }

            // Phase 4: Message of the Day (MOTD) Banner
            MessageOfTheDayBanner(
                text = conversation.motdText,
                authorName = conversation.motdAuthorName,
                canEdit = canEditMotd,
                onEditClick = { showMotdDialog = true }
            )

            // Group Announcement Banner
            if (isGroup && conversation.announcementText.isNotBlank()) {
                GroupAnnouncementBanner(
                    text = conversation.announcementText,
                    isAdmin = isGroupAdmin,
                    onEdit = { showAnnouncementDialog = true }
                )
            }

            // Group Topics Bar
            if (isGroup && (topics.isNotEmpty() || isGroupAdmin)) {
                GroupTopicsBar(
                    topics = topics,
                    selectedTopicId = selectedTopicId,
                    isAdmin = isGroupAdmin,
                    onSelectTopic = { selectedTopicId = it },
                    onAddTopic = { showCreateTopicDialog = true },
                    onDeleteTopic = { topic ->
                        if (selectedTopicId == topic.id) selectedTopicId = null
                        vm.deleteGroupTopic(conversation, me, topic)
                    }
                )
            }

            // Disappearing Messages Indicator Strip
            if (conversation.disappearingTtlSec > 0L) {
                Surface(color = rysal.accentSoftBg.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Timer, null, tint = rysal.accentStrong, modifier = Modifier.size(14.dp))
                        val label = when (conversation.disappearingTtlSec) {
                            3600L -> if (strings.isArabic) "ساعة" else "1h"
                            86400L -> if (strings.isArabic) "24 ساعة" else "24h"
                            604800L -> if (strings.isArabic) "7 أيام" else "7d"
                            2592000L -> if (strings.isArabic) "30 يومًا" else "30d"
                            else -> "${conversation.disappearingTtlSec}s"
                        }
                        Text(
                            text = if (strings.isArabic) "الرسائل المؤقتة مفعّلة: تختفي بعد $label" else "Disappearing messages: $label",
                            style = MaterialTheme.typography.labelSmall,
                            color = rysal.accentStrong
                        )
                    }
                }
            }

            // Unlimited Pinned Messages Strip (tap to view all)
            AnimatedVisibility(
                visible = pinnedMessage != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                pinnedMessage?.let { pm ->
                    Surface(
                        color = rysal.headerBarBg.copy(alpha = 0.94f),
                        shadowElevation = 1.dp,
                        modifier = Modifier.clickable { showPinnedDialog = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(rysal.accent)
                            )
                            Spacer(Modifier.width(10.dp))
                            Icon(Icons.Rounded.PushPin, null, tint = rysal.accentStrong, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (strings.isArabic) "رسائل مثبتة (${pinnedMessages.size}) — اضغط للعرض" else "Pinned (${pinnedMessages.size}) — tap to view",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = rysal.accentStrong
                                )
                                Text(
                                    text = pm.text.ifBlank { pm.attachmentName ?: "Media" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Message Feed with Date Headers, Call Schedules, Group Polls & Phase 2 Reactions
            val scheduleFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale.getDefault()) }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // Pending/Confirmed Call Schedule Cards
                itemsIndexed(callSchedules, key = { _, cs -> "cs_${cs.id}" }) { _, cs ->
                    if (cs.statusEnum != CallScheduleStatus.CANCELLED && cs.statusEnum != CallScheduleStatus.DECLINED) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .border(0.8.dp, rysal.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Schedule, null, tint = rysal.accentStrong, modifier = Modifier.size(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (strings.isArabic) "موعد مكالمة (${if (cs.callType == CallType.VIDEO.name) "فيديو" else "صوت"}) • ${cs.status}"
                                        else "Scheduled ${cs.callType} Call • ${cs.status}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = rysal.accentStrong
                                    )
                                    Text(
                                        text = scheduleFmt.format(Date(cs.scheduledAtMs)) + (if (cs.note.isNotBlank()) " — ${cs.note}" else ""),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (cs.statusEnum == CallScheduleStatus.PENDING && cs.proposerUid != me.uid) {
                                    TextButton(onClick = { vm.respondCallSchedule(conversation.id, cs.id, CallScheduleStatus.CONFIRMED) }) {
                                        Text(if (strings.isArabic) "تأكيد" else "Accept", color = rysal.accentStrong)
                                    }
                                    TextButton(onClick = { vm.respondCallSchedule(conversation.id, cs.id, CallScheduleStatus.DECLINED) }) {
                                        Text(if (strings.isArabic) "رفض" else "Decline", color = CrimsonDanger)
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline Group Polls
                if (isGroup) {
                    itemsIndexed(polls, key = { _, poll -> "poll_${poll.id}" }) { _, poll ->
                        GroupPollCard(
                            poll = poll,
                            myUid = me.uid,
                            canClose = isGroupAdmin || poll.createdByUid == me.uid,
                            onVote = { idx -> vm.voteGroupPoll(conversation.id, poll, me, idx) },
                            onClose = { vm.closeGroupPoll(conversation, poll, me) }
                        )
                    }
                }

                if (filteredMessages.isEmpty() && pendingQueue.isEmpty()) {
                    item(key = "empty_chat_hint") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 48.dp, start = 24.dp, end = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = rysal.datePillBg,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.border(0.7.dp, rysal.accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                            ) {
                                Text(
                                    text = if (strings.isArabic) "ابدأ محادثتك الخاصة بأمان على RYSAL" else "Start your private conversation on RYSAL",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = rysal.datePillText,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }

                itemsIndexed(filteredMessages, key = { _, m -> m.id }) { index, msg ->
                    val currentDay = formatDateHeader(msg.createdAt?.toDate(), strings.isArabic)
                    val prevDay = if (index > 0) formatDateHeader(filteredMessages[index - 1].createdAt?.toDate(), strings.isArabic) else null
                    val showDateHeader = index == 0 || currentDay != prevDay

                    if (showDateHeader) {
                        ChatDateHeaderPill(currentDay)
                    }

                    if (msg.id == dividerTargetId) {
                        UnreadDividerPill()
                    }

                    val isMine = msg.senderUid == me.uid
                    MessageBubbleItem(
                        msg = msg,
                        isMine = isMine,
                        isGroup = isGroup,
                        isPlaying = playingId == msg.id,
                        playbackSpeed = speed,
                        onPlayToggle = { voiceManager.togglePlay(msg.id, msg.mediaInlineData) },
                        onCycleSpeed = { voiceManager.cycleSpeed() },
                        onOpenImage = { viewingImageBase64 = it },
                        onReply = { replyTarget = msg; editTarget = null },
                        onEdit = { editTarget = msg; input = msg.text; replyTarget = null },
                        onForward = { forwardTarget = msg },
                        onPin = { vm.togglePinMessage(conversation.id, msg) },
                        onDeleteForMe = { vm.deleteForMe(conversation.id, msg) },
                        onDeleteForAll = { vm.deleteForAll(conversation.id, msg.id) },
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("RYSAL", msg.text))
                            vm.notify("تم النسخ")
                        },
                        selectionMode = selectionMode,
                        isSelected = msg.id in selectedMessageIds,
                        onToggleSelect = {
                            selectedMessageIds = if (msg.id in selectedMessageIds) {
                                selectedMessageIds - msg.id
                            } else {
                                selectedMessageIds + msg.id
                            }
                        },
                        myUid = me.uid,
                        onReact = { emoji ->
                            ChatFeedbackHelper.gentleReaction(localView, prefs.chatSoundsEnabled, prefs.reduceMotion)
                            vm.toggleReaction(conversation.id, msg, me.displayName, emoji)
                        },
                        onOpenReactionsDetail = { reactionDetailMsg = msg },
                        onOpenMoreEmojis = { emojiPickerMsg = msg },
                        onJumpToReply = { targetId ->
                            val idx = filteredMessages.indexOfFirst { it.id == targetId }
                            if (idx >= 0) coroutineScope.launch { listState.animateScrollToItem(idx) }
                        },
                        onOpenEditHistory = { editHistoryMsg = msg },
                        showEditHistoryLink = me.showEditHistory,
                        onSuspiciousTap = { title, details, url -> securityWarning = Triple(title, details, url) },
                        onToggleStar = { vm.toggleStarMessage(conversation.id, msg) },
                        playbackPositionMs = if (playingId == msg.id) playbackPositionMs else 0,
                        playbackDurationMs = if (playingId == msg.id) playbackDurationMs else 0,
                        onSeekTo = { posMs -> if (playingId == msg.id) voiceManager.seekTo(posMs) },
                        onOpenAttachment = { target ->
                            val cached = MediaDeviceHelper.findCachedMediaFile(context, target.id, target.attachmentName)
                            if (target.messageType == MessageType.VIDEO) {
                                if (cached != null) {
                                    playingVideo = Uri.fromFile(cached) to (target.attachmentName ?: "Video")
                                } else {
                                    vm.notify(
                                        if (strings.isArabic)
                                            "الفيديو غير محفوظ محليًا على هذا الجهاز. النقل السحابي الكامل للفيديو يتطلب تفعيل Firebase Storage."
                                        else
                                            "Video is not cached on this device. Remote video transfer requires Firebase Storage."
                                    )
                                }
                            } else {
                                if (cached != null) {
                                    when (MediaDeviceHelper.openFileSafely(context, cached, target.attachmentMime, target.attachmentName)) {
                                        FileOpenOutcome.OPENED -> Unit
                                        FileOpenOutcome.NO_VIEWER_APP -> vm.notify(if (strings.isArabic) "لا يوجد تطبيق مثبت لفتح هذا النوع من الملفات." else "No app installed to open this file type.")
                                        FileOpenOutcome.DANGEROUS_BLOCKED -> vm.notify(if (strings.isArabic) "تم حظر فتح الملف لأسباب أمنية." else "Blocked opening unsafe file.")
                                        else -> vm.notify(if (strings.isArabic) "تعذّر فتح الملف." else "Could not open file.")
                                    }
                                } else {
                                    vm.notify(
                                        if (strings.isArabic)
                                            "الملف غير محفوظ محليًا على هذا الجهاز. النقل السحابي للملفات يتطلب تفعيل Firebase Storage."
                                        else
                                            "File is not cached locally. Cross-device file transfer requires Firebase Storage."
                                    )
                                }
                            }
                        },
                        customOutgoingBg = chatBubblePreset.outgoingBg(rysal.isDark),
                        customOutgoingFg = chatBubblePreset.outgoingFg(rysal.isDark),
                        customBorder = chatBubblePreset.border(rysal.isDark),
                        onRemind = { reminderTargetMessage = msg }
                    )
                }

                itemsIndexed(pendingQueue, key = { _, p -> "pending_${p.messageId}" }) { _, pending ->
                    PendingMessageBubble(pending = pending, onRetry = { vm.retryPending(pending) })
                }
            }

            // Reply / Edit Floating Preview Banner
            AnimatedVisibility(
                visible = replyTarget != null || editTarget != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = rysal.composerInputBg,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(rysal.accent)
                        )
                        Spacer(Modifier.width(10.dp))
                        Icon(
                            if (editTarget != null) Icons.Rounded.Edit else Icons.AutoMirrored.Rounded.Reply,
                            null,
                            tint = rysal.accentStrong,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = editTarget?.let {
                                    if (strings.isArabic) "تعديل الرسالة" else "Edit message"
                                } ?: replyTarget?.senderName.orEmpty(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = rysal.accentStrong
                            )
                            Text(
                                text = editTarget?.text ?: replyTarget?.text.orEmpty(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { replyTarget = null; editTarget = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.cancel, tint = rysal.bubbleMeta)
                        }
                    }
                }
            }

            // Voice Preview Bar before Sending
            AnimatedVisibility(
                visible = previewVoice != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                previewVoice?.let { v ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = rysal.accentSoftBg,
                        shadowElevation = 3.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { voiceManager.togglePlay("preview", v.inlineBase64, v.file) }) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(rysal.accentStrong),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (playingId == "preview") Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        null,
                                        tint = rysal.onAccent
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.previewVoice,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = rysal.accentStrong
                                )
                                Text(
                                    text = formatVoiceDuration(v.durationSec.toLong()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = rysal.bubbleMeta
                                )
                            }
                            IconButton(onClick = { previewVoice = null; v.file.delete() }) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = CrimsonDanger)
                            }
                            IconButton(
                                enabled = !v.exceedsInlineLimit && !v.inlineBase64.isNullOrBlank(),
                                onClick = {
                                    vm.sendMessage(
                                        conv = conversation,
                                        me = me,
                                        text = "",
                                        type = MessageType.VOICE,
                                        mediaInlineData = v.inlineBase64,
                                        voiceDurationSec = v.durationSec,
                                        waveform = v.waveform,
                                        topicId = selectedTopicId
                                    )
                                    previewVoice = null
                                },
                                modifier = Modifier.testTag("send_voice_note_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (!v.exceedsInlineLimit && !v.inlineBase64.isNullOrBlank()) rysal.accent else rysal.bubbleMeta.copy(alpha = 0.4f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = strings.send,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Replies Bar (when enabled & composer is empty)
            AnimatedVisibility(visible = prefs.quickRepliesEnabled && input.isBlank() && !recording && editTarget == null && previewVoice == null) {
                val quickReplies = if (strings.isArabic) {
                    listOf("تمام 👍", "شكرًا جزيلًا 🙏", "في الطريق", "سأتصل بك لاحقًا", "ممتاز ✅")
                } else {
                    listOf("Got it 👍", "Thanks! 🙏", "On my way", "Call you later", "Great ✅")
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(quickReplies) { qr ->
                        Surface(
                            color = rysal.composerInputBg.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .border(0.6.dp, rysal.dividerSubtle, RoundedCornerShape(16.dp))
                                .clickable {
                                    vm.sendMessage(conversation, me, qr, replyTo = replyTarget, topicId = selectedTopicId)
                                    replyTarget = null
                                }
                        ) {
                            Text(
                                text = qr,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // WhatsApp-style Floating Pill Composer Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                if (recording) {
                    val pulse = rememberInfiniteTransition(label = "recPulse")
                    val dotAlpha by pulse.animateFloat(
                        initialValue = 1f,
                        targetValue = 0.25f,
                        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
                        label = "dotAlpha"
                    )
                    Surface(
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(25.dp),
                        color = rysal.composerInputBg,
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .alpha(dotAlpha)
                                    .clip(CircleShape)
                                    .background(CrimsonDanger)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = formatVoiceDuration(recordSec.toLong()),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (strings.isArabic) "جاري التسجيل..." else "Recording...",
                                color = CrimsonDanger,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { recording = false; voiceManager.cancelRecording() }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Cancel", tint = CrimsonDanger)
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(rysal.accent)
                            .clickable {
                                recording = false
                                when (val res = voiceManager.stopRecordingDetailed()) {
                                    is VoiceStopResult.Success -> {
                                        previewVoice = res.note
                                        if (res.note.exceedsInlineLimit) {
                                            vm.notify(
                                                if (strings.isArabic)
                                                    "التسجيل يتجاوز الحد المباشر في Firestore. لإرسال تسجيلات طويلة يلزم تفعيل Firebase Storage."
                                                else
                                                    "Recording exceeds inline Firestore limit. Firebase Storage is required for long recordings."
                                            )
                                        }
                                    }
                                    is VoiceStopResult.Failure -> {
                                        val msg = when (res.reason) {
                                            VoiceStopError.TOO_SHORT -> if (strings.isArabic) "التسجيل قصير جدًا" else "Recording too short"
                                            VoiceStopError.EMPTY_OR_CORRUPT -> if (strings.isArabic) "التسجيل فارغ أو غير صالح" else "Recording empty or invalid"
                                            VoiceStopError.RECORDER_FAILURE -> if (strings.isArabic) "تعذّر حفظ التسجيل الصوتي" else "Could not save voice recording"
                                        }
                                        vm.notify(msg)
                                    }
                                }
                            }
                            .testTag("stop_recording_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                } else {
                    // Floating Input Pill
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(26.dp),
                        color = rysal.composerInputBg,
                        shadowElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Box {
                                IconButton(onClick = { showAttachMenu = true }) {
                                    Icon(
                                        Icons.Rounded.AttachFile,
                                        contentDescription = "Attach",
                                        tint = rysal.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showAttachMenu,
                                    onDismissRequest = { showAttachMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Image, null, tint = rysal.accentStrong) },
                                        text = { Text(if (strings.isArabic) "صورة من المعرض" else "Photo from gallery") },
                                        onClick = {
                                            showAttachMenu = false
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.PhotoCamera, null, tint = rysal.accentStrong) },
                                        text = { Text(if (strings.isArabic) "التقاط صورة بالكاميرا" else "Take photo") },
                                        onClick = {
                                            showAttachMenu = false
                                            val hasCam = ContextCompat.checkSelfPermission(
                                                context, Manifest.permission.CAMERA
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasCam) launchCameraCapture()
                                            else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Videocam, null, tint = rysal.accentStrong) },
                                        text = { Text(if (strings.isArabic) "فيديو" else "Video") },
                                        onClick = {
                                            showAttachMenu = false
                                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.AttachFile, null, tint = rysal.accent) },
                                        text = { Text(if (strings.isArabic) "مستند أو ملف" else "Document or file") },
                                        onClick = {
                                            showAttachMenu = false
                                            docPicker.launch(arrayOf("*/*"))
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.Schedule, null, tint = rysal.accent) },
                                        text = { Text(if (strings.isArabic) "جدولة مكالمة" else "Schedule call") },
                                        onClick = {
                                            showAttachMenu = false
                                            showCallScheduleDialog = true
                                        }
                                    )
                                    if (isGroup) {
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.HowToVote, null, tint = rysal.accentStrong) },
                                            text = { Text(if (strings.isArabic) "إنشاء استطلاع رأي" else "Create poll") },
                                            onClick = {
                                                showAttachMenu = false
                                                showCreatePollDialog = true
                                            }
                                        )
                                        if (isGroupAdmin) {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Campaign, null, tint = rysal.accentStrong) },
                                                text = { Text(if (strings.isArabic) "إعلان مثبت للمجموعة" else "Pinned announcement") },
                                                onClick = {
                                                    showAttachMenu = false
                                                    showAnnouncementDialog = true
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 13.dp, horizontal = 2.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (input.isEmpty()) {
                                    Text(
                                        text = strings.typeMessageHint,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = rysal.bubbleMeta,
                                        maxLines = 1
                                    )
                                }
                                BasicTextField(
                                    value = input,
                                    onValueChange = {
                                        input = it
                                        if (prefs.showTypingIndicator) vm.setTyping(conversation.id, it.isNotBlank())
                                        else vm.setTyping(conversation.id, false)
                                        vm.saveDraft(conversation.id, it)
                                    },
                                    maxLines = 5,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(rysal.accentStrong),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("chat_message_input")
                                )
                            }

                            if (input.isEmpty()) {
                                IconButton(
                                    onClick = {
                                        val hasCam = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasCam) launchCameraCapture()
                                        else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    modifier = Modifier.testTag("chat_camera_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.PhotoCamera,
                                        contentDescription = if (strings.isArabic) "التقاط صورة" else "Capture photo",
                                        tint = rysal.bubbleMeta,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(7.dp))

                    // Morphing Send / Mic Circular Action Button
                    AnimatedContent(
                        targetState = input.isNotBlank(),
                        transitionSpec = {
                            (fadeIn(tween(140)) + scaleIn(tween(140), initialScale = 0.78f)) togetherWith
                                (fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 0.78f))
                        },
                        label = "sendMicMorph"
                    ) { hasText ->
                        if (hasText) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(rysal.accent)
                                    .clickable {
                                        val textToSend = input
                                        input = ""
                                        vm.saveDraft(conversation.id, "")
                                        ChatFeedbackHelper.gentleTap(localView, prefs.chatSoundsEnabled, prefs.reduceMotion)
                                        val et = editTarget
                                        if (et != null) {
                                            vm.editMessageWithHistory(conversation.id, et, textToSend)
                                            editTarget = null
                                        } else {
                                            vm.sendMessage(
                                                conv = conversation,
                                                me = me,
                                                text = textToSend,
                                                replyTo = replyTarget,
                                                topicId = selectedTopicId
                                            )
                                            replyTarget = null
                                        }
                                    }
                                    .testTag("chat_send_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = strings.send,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(rysal.accent)
                                    .clickable {
                                        val hasPerm = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasPerm) {
                                            if (voiceManager.startRecording()) recording = true
                                            else vm.notify("تعذر تشغيل الميكروفون")
                                        } else {
                                            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                    .testTag("chat_voice_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Mic,
                                    contentDescription = strings.holdToRecord,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-screen Zoomable Photo Viewer Dialog
    viewingImageBase64?.let { imgB64 ->
        ZoomableImageViewerDialog(
            base64 = imgB64,
            onDismiss = { viewingImageBase64 = null }
        )
    }

    // Pre-send Image Preview Dialog
    previewImage?.let { prepared ->
        ImagePreviewSendDialog(
            prepared = prepared,
            onConfirmSend = { caption ->
                previewImage = null
                vm.sendMessage(
                    conv = conversation,
                    me = me,
                    text = caption,
                    type = MessageType.IMAGE,
                    mediaInlineData = prepared.base64,
                    attachmentName = prepared.originalName,
                    attachmentMime = "image/jpeg",
                    attachmentSizeBytes = prepared.compressedBytes.toLong(),
                    topicId = selectedTopicId
                )
            },
            onDismiss = { previewImage = null }
        )
    }

    // Pre-send Video Preview Dialog
    previewVideo?.let { (uri, info, meta) ->
        VideoPreviewSendDialog(
            fileInfo = info,
            metadata = meta,
            onConfirmSend = {
                previewVideo = null
                val reservedId = "msg_${UUID.randomUUID().toString().replace("-", "")}"
                coroutineScope.launch {
                    val ext = MediaValidation.extractExtension(info.name).ifBlank { "mp4" }
                    withContext(Dispatchers.IO) {
                        MediaDeviceHelper.copyUriToMediaCache(context, uri, reservedId, ext)
                    }
                    vm.sendMessageWithId(
                        messageId = reservedId,
                        conv = conversation,
                        me = me,
                        text = info.name,
                        type = MessageType.VIDEO,
                        voiceDurationSec = (meta.durationMs / 1000L).coerceAtLeast(0L),
                        attachmentName = info.name,
                        attachmentMime = info.mimeType,
                        attachmentSizeBytes = info.sizeBytes,
                        topicId = selectedTopicId
                    )
                }
            },
            onDismiss = { previewVideo = null }
        )
    }

    // Pre-send Document/File Preview Dialog
    previewFile?.let { (uri, info) ->
        FilePreviewSendDialog(
            fileInfo = info,
            onConfirmSend = {
                previewFile = null
                val reservedId = "msg_${UUID.randomUUID().toString().replace("-", "")}"
                coroutineScope.launch {
                    val ext = MediaValidation.extractExtension(info.name)
                    withContext(Dispatchers.IO) {
                        MediaDeviceHelper.copyUriToMediaCache(context, uri, reservedId, ext)
                    }
                    vm.sendMessageWithId(
                        messageId = reservedId,
                        conv = conversation,
                        me = me,
                        text = info.name,
                        type = MessageType.FILE,
                        attachmentName = info.name,
                        attachmentMime = info.mimeType,
                        attachmentSizeBytes = info.sizeBytes,
                        topicId = selectedTopicId
                    )
                }
            },
            onDismiss = { previewFile = null }
        )
    }

    // In-App Video Player Dialog
    playingVideo?.let { (uri, title) ->
        VideoPlayerDialog(
            videoUri = uri,
            title = title,
            onDismiss = { playingVideo = null }
        )
    }

    if (processingMedia) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text(if (strings.isArabic) "جاري تجهيز الوسائط..." else "Preparing media...") },
            text = { Text(if (strings.isArabic) "يتم التحقق من الصيغة والحجم وضبط الاتجاه." else "Validating format, size, and orientation.") }
        )
    }

    // Forward Dialog
    forwardTarget?.let { ft ->
        AlertDialog(
            onDismissRequest = { forwardTarget = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (strings.isArabic) "إعادة توجيه إلى" else "Forward to", color = rysal.accentStrong, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    allConversations.filter { it.id != conversation.id }.take(12).forEach { dest ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    vm.sendMessage(
                                        conv = dest,
                                        me = me,
                                        text = ft.text,
                                        type = ft.messageType,
                                        forwarded = true,
                                        mediaInlineData = ft.mediaInlineData,
                                        voiceDurationSec = ft.voiceDurationSec,
                                        waveform = ft.waveform?.map { it.toInt() },
                                        attachmentName = ft.attachmentName,
                                        attachmentMime = ft.attachmentMime,
                                        attachmentSizeBytes = ft.attachmentSizeBytes
                                    )
                                    forwardTarget = null
                                    vm.notify("تمت إعادة التوجيه بنفس الجودة")
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val destTitle = peerDir.conversationTitle(dest, me.uid)
                            LuxuryAvatar(name = destTitle, size = 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(destTitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { forwardTarget = null }) { Text(strings.close) } }
        )
    }

    // Conversation / Group Info & Report Dialog
    if (showInfoSheet) {
        AlertDialog(
            onDismissRequest = { showInfoSheet = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val sheetTitle = peerDir.conversationTitle(conversation, me.uid)
                    LuxuryAvatar(name = sheetTitle, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(sheetTitle, color = rysal.accentStrong, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (conversation.conversationType == ConversationType.GROUP) {
                        Text(conversation.description.ifBlank { "مجموعة RYSAL" })
                        Text("رابط الدعوة: rysal://group/${conversation.inviteCode}", color = rysal.accent, style = MaterialTheme.typography.bodyMedium)
                        Text("الأعضاء: ${conversation.memberUids.size}", color = rysal.bubbleMeta)
                    } else {
                        val infoPeerUid = conversation.memberUids.firstOrNull { it != me.uid }
                        val freshUname = peerDir.usernameFor(infoPeerUid, conversation.peerUsername(me.uid))
                        Text("@$freshUname", color = rysal.accent, fontWeight = FontWeight.Medium)
                    }
                    HorizontalDivider(color = rysal.dividerSubtle)
                    TextButton(onClick = { showInfoSheet = false; showReportDialog = true }) {
                        Text(if (strings.isArabic) "الإبلاغ عن المستخدم" else "Report User", color = CrimsonDanger)
                    }
                    if (conversation.conversationType == ConversationType.GROUP) {
                        if (conversation.ownerUid == me.uid) {
                            TextButton(onClick = { showInfoSheet = false; vm.deleteGroup(conversation, onBack) }) {
                                Text(if (strings.isArabic) "حذف المجموعة" else "Delete Group", color = CrimsonDanger)
                            }
                        } else {
                            TextButton(onClick = { showInfoSheet = false; vm.leaveGroup(conversation, onBack) }) {
                                Text(if (strings.isArabic) "مغادرة المجموعة" else "Leave Group", color = CrimsonDanger)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showInfoSheet = false }) { Text(strings.close) } }
        )
    }

    if (showReportDialog) {
        var reason by remember { mutableStateOf("إزعاج أو محتوى مسيء") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (strings.isArabic) "إرسال بلاغ للمراجعة" else "Submit Report", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("السبب") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = details, onValueChange = { details = it }, label = { Text("تفاصيل إضافية") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val peer = conversation.memberUids.firstOrNull { it != me.uid } ?: ""
                    if (peer.isNotBlank()) {
                        vm.submitReport(peer, peerDir.usernameFor(peer, conversation.peerUsername(me.uid)).ifBlank { "user" }, reason, details)
                    }
                    showReportDialog = false
                }) { Text(strings.send, color = CrimsonDanger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showReportDialog = false }) { Text(strings.cancel) } }
        )
    }

    // --- PHASE 2 DIALOGS ---
    reactionDetailMsg?.let { m ->
        val latest = visibleMessages.firstOrNull { it.id == m.id } ?: m
        ReactionDetailsDialog(
            msg = latest,
            myUid = me.uid,
            onSelectEmoji = { emoji -> vm.toggleReaction(conversation.id, latest, me.displayName, emoji) },
            onDismiss = { reactionDetailMsg = null }
        )
    }

    emojiPickerMsg?.let { m ->
        FullEmojiPickerDialog(
            currentEmoji = m.reactions[me.uid],
            onSelect = { emoji -> vm.toggleReaction(conversation.id, m, me.displayName, emoji) },
            onDismiss = { emojiPickerMsg = null }
        )
    }

    editHistoryMsg?.let { m ->
        EditHistoryDialog(msg = m, onDismiss = { editHistoryMsg = null })
    }

    if (showPinnedDialog) {
        PinnedMessagesDialog(
            pinnedMessages = pinnedMessages,
            onJumpToMessage = { id ->
                val idx = filteredMessages.indexOfFirst { it.id == id }
                if (idx >= 0) coroutineScope.launch { listState.animateScrollToItem(idx) }
            },
            onUnpin = { vm.togglePinMessage(conversation.id, it) },
            onDismiss = { showPinnedDialog = false }
        )
    }

    if (showMediaHub) {
        ChatMediaHubDialog(
            messages = visibleMessages,
            onOpenImage = { showMediaHub = false; viewingImageBase64 = it },
            onDismiss = { showMediaHub = false },
            onOpenAttachment = { target ->
                showMediaHub = false
                val cached = MediaDeviceHelper.findCachedMediaFile(context, target.id, target.attachmentName)
                if (target.messageType == MessageType.VIDEO) {
                    if (cached != null) {
                        playingVideo = Uri.fromFile(cached) to (target.attachmentName ?: "Video")
                    } else {
                        vm.notify(
                            if (strings.isArabic)
                                "الفيديو غير محفوظ محليًا على هذا الجهاز. النقل السحابي الكامل يتطلب Firebase Storage."
                            else
                                "Video is not cached on this device. Remote transfer requires Firebase Storage."
                        )
                    }
                } else {
                    if (cached != null) {
                        when (MediaDeviceHelper.openFileSafely(context, cached, target.attachmentMime, target.attachmentName)) {
                            FileOpenOutcome.OPENED -> Unit
                            FileOpenOutcome.NO_VIEWER_APP -> vm.notify(if (strings.isArabic) "لا يوجد تطبيق مثبت لفتح هذا الملف." else "No app installed to open this file.")
                            FileOpenOutcome.DANGEROUS_BLOCKED -> vm.notify(if (strings.isArabic) "تم حظر فتح الملف لأسباب أمنية." else "Blocked unsafe file.")
                            else -> vm.notify(if (strings.isArabic) "تعذّر فتح الملف." else "Could not open file.")
                        }
                    } else {
                        vm.notify(
                            if (strings.isArabic)
                                "الملف غير محفوظ محليًا على هذا الجهاز. النقل السحابي يتطلب Firebase Storage."
                            else
                                "File is not cached locally. Remote transfer requires Firebase Storage."
                        )
                    }
                }
            }
        )
    }

    if (showDisappearingDialog) {
        DisappearingTimerDialog(
            currentTtlSec = conversation.disappearingTtlSec,
            onSelect = { ttl -> vm.setDisappearingTimer(conversation.id, ttl) },
            onDismiss = { showDisappearingDialog = false }
        )
    }

    if (showMuteDialog) {
        MuteDurationDialog(
            isCurrentlyMuted = prefs.isChatMutedNow(conversation.id) || me.uid in conversation.mutedBy,
            onSelectUntilMs = { untilMs ->
                onSetChatMuteUntil?.invoke(untilMs)
                val currentlyFlagged = me.uid in conversation.mutedBy
                if ((untilMs == null && currentlyFlagged) || (untilMs == Long.MAX_VALUE && !currentlyFlagged)) {
                    vm.toggleConvFlag(conversation, "mutedBy")
                }
                vm.notify(if (untilMs == null) "تم إلغاء كتم المحادثة" else "تم كتم إشعارات المحادثة")
            },
            onDismiss = { showMuteDialog = false }
        )
    }

    if (showCallScheduleDialog) {
        CallScheduleDialog(
            onSubmit = { atMs, type, note -> vm.proposeCallSchedule(conversation, me, atMs, type, note) },
            onDismiss = { showCallScheduleDialog = false }
        )
    }

    if (showCreateTopicDialog) {
        CreateTopicDialog(
            onDismiss = { showCreateTopicDialog = false },
            onCreate = { title ->
                vm.createGroupTopic(conversation, me, title)
                showCreateTopicDialog = false
            }
        )
    }

    if (showCreatePollDialog) {
        CreatePollDialog(
            onDismiss = { showCreatePollDialog = false },
            onCreate = { q, opts, multi, hide ->
                vm.createGroupPoll(conversation, me, q, opts, multi, hide)
                showCreatePollDialog = false
            }
        )
    }

    if (showAnnouncementDialog) {
        GroupAnnouncementEditorDialog(
            currentText = conversation.announcementText,
            onDismiss = { showAnnouncementDialog = false },
            onSave = { txt ->
                vm.setGroupAnnouncement(conversation, me, txt)
                showAnnouncementDialog = false
            }
        )
    }

    if (showGroupAdminDialog && isGroup) {
        GroupManagementDialog(
            conversation = conversation,
            myUid = me.uid,
            joinRequests = joinRequests,
            adminLogs = adminLogs,
            violations = violations,
            onDismiss = { showGroupAdminDialog = false },
            onUpdatePermissions = { canSend, canEdit, canAdd, reqApp, antiSpam ->
                vm.updateGroupPermissions(conversation, me, canSend, canEdit, canAdd, reqApp, antiSpam)
            },
            onEditAnnouncement = { showAnnouncementDialog = true },
            onPromoteMember = { uid, makeAdmin -> vm.setGroupMemberAdmin(conversation, me, uid, makeAdmin) },
            onKickMember = { uid -> vm.kickGroupMember(conversation, me, uid) },
            onApproveRequest = { req -> vm.approveJoinRequest(conversation, req, me) },
            onRejectRequest = { req -> vm.rejectJoinRequest(conversation, req, me) },
            onReviewViolation = { vid -> vm.markViolationReviewed(conversation.id, vid) }
        )
    }

    securityWarning?.let { (title, details, url) ->
        SecurityWarningDialog(
            title = title,
            details = details,
            onProceed = {
                securityWarning = null
                if (!url.isNullOrBlank()) {
                    runCatching { uriHandler.openUri(if (url.startsWith("http", true)) url else "https://$url") }
                }
            },
            onDismiss = { securityWarning = null }
        )
    }

    pendingRiskyFile?.let { (name, mime, size) ->
        SecurityWarningDialog(
            title = if (strings.isArabic) "تحذير ملف قد يكون خطيرًا" else "Potentially Dangerous File",
            details = if (strings.isArabic) "اسم الملف: $name\nامتداد تنفيذي أو مشبوه قد يضر بالجهاز." else "File: $name\nFlagged extension.",
            onProceed = {
                pendingRiskyFile = null
                vm.sendMessage(
                    conv = conversation,
                    me = me,
                    text = name,
                    type = if (mime.startsWith("video/")) MessageType.VIDEO else MessageType.FILE,
                    attachmentName = name,
                    attachmentMime = mime,
                    attachmentSizeBytes = size,
                    topicId = selectedTopicId
                )
            },
            onDismiss = { pendingRiskyFile = null }
        )
    }

    if (showCustomizationDialog) {
        ChatCustomizationDialog(
            currentCustomization = chatCustomization,
            onDismiss = { showCustomizationDialog = false },
            onSave = { updated ->
                vm.saveChatCustomization(conversation.id, updated)
                coroutineScope.launch { app?.preferencesManager?.setChatCustomizationRaw(conversation.id, updated.encode()) }
                showCustomizationDialog = false
            },
            onResetDefault = {
                vm.resetChatCustomization(conversation.id)
                coroutineScope.launch { app?.preferencesManager?.setChatCustomizationRaw(conversation.id, null) }
                showCustomizationDialog = false
            }
        )
    }

    if (showMotdDialog) {
        MessageOfTheDayEditorDialog(
            initialText = conversation.motdText,
            onDismiss = { showMotdDialog = false },
            onSave = { text ->
                vm.setMessageOfTheDay(conversation, text, me.displayName)
                showMotdDialog = false
            },
            onDelete = {
                vm.setMessageOfTheDay(conversation, "", me.displayName)
                showMotdDialog = false
            }
        )
    }

    reminderTargetMessage?.let { targetMsg ->
        MessageReminderEditorDialog(
            messageSnippet = targetMsg.text.ifBlank { targetMsg.attachmentName ?: targetMsg.messageType.name },
            onDismiss = { reminderTargetMessage = null },
            onSave = { note, triggerMs ->
                vm.upsertReminder(
                    context = context,
                    conversationId = conversation.id,
                    conversationTitle = conversation.displayTitle(me.uid),
                    messageId = targetMsg.id,
                    messageSnippet = targetMsg.text.ifBlank { targetMsg.attachmentName ?: targetMsg.messageType.name },
                    note = note,
                    triggerAtMs = triggerMs
                )
                reminderTargetMessage = null
            }
        )
    }

    if (showUpcomingRemindersDialog) {
        val allReminders by vm.reminders.collectAsStateWithLifecycle()
        UpcomingRemindersDialog(
            reminders = allReminders,
            onDismiss = { showUpcomingRemindersDialog = false },
            onDelete = { id -> vm.deleteReminder(context, id) }
        )
    }
}
