package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.ArabicStrings
import com.example.core.EnglishStrings
import com.example.core.LocalAppStrings
import com.example.data.calls.RysalCallManager
import com.example.data.firebase.RysalPeerDirectory
import com.example.data.firebase.RysalPhase2Repository
import com.example.data.firebase.RysalPhase4Repository
import com.example.data.firebase.RysalPresenceManager
import com.example.data.firebase.RysalRepository
import com.example.data.firebase.RysalSocialRepository
import com.example.data.firebase.signOutUser
import com.example.data.local.AppPreferences
import com.example.data.model.AccountStatus
import com.example.data.model.CallType
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallScreenOverlay
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.ChatRoomScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.OwnerAdminDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashOverlay
import com.example.ui.screens.StarredMessagesScreen
import com.example.ui.screens.StoriesScreen
import com.example.ui.screens.SuspendedAccountScreen
import com.example.ui.components.UnreadBadgePill
import com.example.ui.theme.RysalTheme
import com.example.ui.viewmodel.OwnerAdminViewModel
import com.example.ui.viewmodel.RysalSessionViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as RysalApplication
        setContent {
            val prefs by app.preferencesManager.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
            val strings = if (prefs.language == "ar") ArabicStrings else EnglishStrings
            val scope = rememberCoroutineScope()

            CompositionLocalProvider(LocalAppStrings provides strings) {
                RysalTheme(themeMode = prefs.themeMode, language = prefs.language, reduceMotion = prefs.reduceMotion) {
                    RysalRoot(
                        app = app,
                        prefs = prefs,
                        onSetLanguage = { lang -> scope.launch { app.preferencesManager.setLanguage(lang) } },
                        onSetTheme = { mode -> scope.launch { app.preferencesManager.setThemeMode(mode) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun RysalRoot(
    app: RysalApplication,
    prefs: AppPreferences,
    onSetLanguage: (String) -> Unit,
    onSetTheme: (com.example.data.local.ThemeMode) -> Unit
) {
    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (showSplash) {
        SplashOverlay(onFinished = { showSplash = false })
        return
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            language = prefs.language,
            onToggleLanguage = { onSetLanguage(if (prefs.language == "ar") "en" else "ar") },
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedRysalApp(
                app = app,
                currentUserId = uid,
                email = user.email.orEmpty(),
                emailVerified = user.isEmailVerified,
                defaultDisplayName = user.displayName.orEmpty(),
                prefs = prefs,
                onSetLanguage = onSetLanguage,
                onSetTheme = onSetTheme
            )
        }
    }
}

@Composable
private fun AuthenticatedRysalApp(
    app: RysalApplication,
    currentUserId: String,
    email: String,
    emailVerified: Boolean,
    defaultDisplayName: String,
    prefs: AppPreferences,
    onSetLanguage: (String) -> Unit,
    onSetTheme: (com.example.data.local.ThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val vm: RysalSessionViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY]) as RysalApplication
                val db = FirebaseFirestore.getInstance(application.getString(R.string.firestore_database_id))
                val repo = RysalRepository(db, application.database.cacheDao())
                val social = RysalSocialRepository(db, repo)
                val phase2 = RysalPhase2Repository(db, application.database.cacheDao())
                val phase4 = RysalPhase4Repository(db, application.database.cacheDao())
                RysalSessionViewModel(
                    repo = repo,
                    socialRepo = social,
                    currentUserId = currentUserId,
                    appVersionCode = BuildConfig.VERSION_CODE.toLong(),
                    phase2Repo = phase2,
                    phase4Repo = phase4
                )
            }
        }
    )

    // Request POST_NOTIFICATIONS runtime permission on Android 13+
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Flush offline queued messages automatically whenever network comes back online!
    DisposableEffect(context) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                vm.flushPendingQueue()
            }
        }
        try {
            cm?.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
        }
        onDispose {
            try { cm?.unregisterNetworkCallback(callback) } catch (_: Exception) {}
        }
    }

    LaunchedEffect(Unit) {
        vm.toastMessage.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    val ownerLockState by vm.ownerLockState.collectAsStateWithLifecycle()
    val profileState by vm.userProfileState.collectAsStateWithLifecycle()

    val doSignOut: () -> Unit = {
        signOutUser(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = { vm.repo.updatePresence(false) }
        )
    }

    when {
        ownerLockState is UiState.Loading || profileState is UiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = com.example.ui.theme.LocalRysalColors.current.accentStrong)
            }
        }
        ownerLockState is UiState.Success && profileState is UiState.Success && (profileState as UiState.Success).data == null -> {
            val lock = (ownerLockState as UiState.Success).data
            val busy by vm.onboardingBusy.collectAsStateWithLifecycle()
            val err by vm.onboardingError.collectAsStateWithLifecycle()
            OnboardingScreen(
                email = email,
                defaultDisplayName = defaultDisplayName,
                emailVerified = emailVerified,
                ownerLock = lock,
                busy = busy,
                errorText = err,
                onSubmit = { u, dn, bio ->
                    vm.completeOnboarding(u, dn, bio)
                },
                onSignOut = doSignOut
            )
        }
        profileState is UiState.Success && (profileState as UiState.Success).data != null -> {
            val me = (profileState as UiState.Success).data!!
            val ownerLock = (ownerLockState as? UiState.Success)?.data
            val isVerifiedOwner = me.userRole == UserRole.OWNER && ownerLock != null && ownerLock.ownerUid == me.uid

            if (me.statusEnum != AccountStatus.ACTIVE) {
                SuspendedAccountScreen(
                    reason = "حالة حسابك حاليًا: ${me.accountStatus}. تواصل مع إدارة RYSAL.",
                    onSignOut = doSignOut
                )
                return
            }

            // Ensure session tracked on login
            LaunchedEffect(me.uid) {
                val sid = prefs.sessionId.ifBlank {
                    UUID.randomUUID().toString().replace("-", "").take(16).also {
                        app.preferencesManager.setSessionId(it)
                    }
                }
                vm.registerCurrentSession(sid)
            }

            val conversations by vm.conversations.collectAsStateWithLifecycle()
            val contacts by vm.contacts.collectAsStateWithLifecycle()
            val requests by vm.friendRequests.collectAsStateWithLifecycle()
            val stories by vm.stories.collectAsStateWithLifecycle()
            val callLogs by vm.callLogs.collectAsStateWithLifecycle()
            val releases by vm.activeReleases.collectAsStateWithLifecycle()
            val sessions by vm.sessions.collectAsStateWithLifecycle()
            val drafts by vm.drafts.collectAsStateWithLifecycle()
            val sysConfig by vm.systemConfig.collectAsStateWithLifecycle()
            val totalUnreadCount by vm.totalUnreadCount.collectAsStateWithLifecycle()
            val starredMessages by vm.starredMessages.collectAsStateWithLifecycle()
            val allReminders by vm.reminders.collectAsStateWithLifecycle()
            val busyFriendActionIds by vm.busyFriendActionIds.collectAsStateWithLifecycle()

            // Auto sign-out when the current session is remotely revoked from another device
            LaunchedEffect(sessions, prefs.sessionId) {
                if (prefs.sessionId.isNotBlank() && sessions.any { it.id == prefs.sessionId && it.revoked }) {
                    vm.notify("تم إنهاء هذه الجلسة من جهاز آخر")
                    doSignOut()
                }
            }

            // Capture lastOpenedAppMs snapshot before updating it on resume
            val prevOpenedMs = remember(me.uid) { prefs.lastOpenedAppMs }
            LaunchedEffect(me.uid) {
                app.preferencesManager.markAppOpened(System.currentTimeMillis())
            }

            val searchLoading by vm.searchLoading.collectAsStateWithLifecycle()
            val searchResult by vm.searchResult.collectAsStateWithLifecycle()
            val searchMessage by vm.searchMessage.collectAsStateWithLifecycle()

            var activeConversation by remember { mutableStateOf<Conversation?>(null) }
            var pendingScrollMessageId by remember { mutableStateOf<String?>(null) }

            // Open reminder target conversation if launched from reminder notification
            val act = context as? ComponentActivity
            val reminderConvId = remember { act?.intent?.getStringExtra("extra_reminder_conv_id") }
            val reminderMsgId = remember { act?.intent?.getStringExtra("extra_reminder_msg_id") }
            LaunchedEffect(conversations, reminderConvId) {
                if (!reminderConvId.isNullOrBlank() && activeConversation == null) {
                    val target = conversations.firstOrNull { it.id == reminderConvId }
                    if (target != null) {
                        pendingScrollMessageId = reminderMsgId
                        activeConversation = target
                        act?.intent?.removeExtra("extra_reminder_conv_id")
                        act?.intent?.removeExtra("extra_reminder_msg_id")
                    }
                }
            }

            var showStarredMessages by remember { mutableStateOf(false) }
            var showOwnerPanel by remember { mutableStateOf(false) }
            LaunchedEffect(isVerifiedOwner) {
                if (!isVerifiedOwner && showOwnerPanel) showOwnerPanel = false
            }
            var selectedTab by remember { mutableIntStateOf(0) }
            val strings = LocalAppStrings.current

            // Show real Android notification when a newer incoming message arrives (respecting timed mute & custom tone)
            var lastNotifiedMap by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
            LaunchedEffect(conversations, prefs.notificationsEnabled, prefs.chatMutedUntilMs, prefs.chatToneUris) {
                if (!prefs.notificationsEnabled) return@LaunchedEffect
                val initial = lastNotifiedMap.isEmpty()
                val updated = lastNotifiedMap.toMutableMap()
                conversations.forEach { conv ->
                    val ts = conv.lastMessageAt?.toDate()?.time ?: 0L
                    val prev = lastNotifiedMap[conv.id] ?: 0L
                    val isIncoming = conv.lastMessageSenderUid.isNotBlank() && conv.lastMessageSenderUid != me.uid
                    val isMuted = me.uid in conv.mutedBy || prefs.isChatMutedNow(conv.id)
                    val isOpen = activeConversation?.id == conv.id
                    if (!initial && isIncoming && !isMuted && !isOpen && ts > prev && conv.lastMessageText.isNotBlank()) {
                        com.example.data.media.NotificationHelper.showMessageNotification(
                            context = context,
                            sender = conv.displayTitle(me.uid),
                            preview = conv.lastMessageText,
                            id = conv.id.hashCode(),
                            customToneUri = prefs.chatToneUris[conv.id]
                        )
                    }
                    if (ts > prev) updated[conv.id] = ts
                }
                lastNotifiedMap = updated
            }

            // Friend request & new story local notifications (respecting category toggles)
            var seenFriendReqIds by remember { mutableStateOf<Set<String>>(emptySet()) }
            LaunchedEffect(requests, prefs.friendNotificationsEnabled) {
                val pendingIn = requests.filter { it.toUid == me.uid && it.statusEnum == com.example.data.model.FriendRequestStatus.PENDING }
                if (seenFriendReqIds.isNotEmpty() && prefs.friendNotificationsEnabled) {
                    pendingIn.filter { it.id !in seenFriendReqIds }.forEach { req ->
                        com.example.data.media.NotificationHelper.showFriendRequestNotification(
                            context = context,
                            fromName = "${req.fromDisplayName} (@${req.fromUsername})",
                            id = req.id.hashCode()
                        )
                    }
                }
                seenFriendReqIds = seenFriendReqIds + pendingIn.map { it.id }
            }

            var seenStoryIds by remember { mutableStateOf<Set<String>>(emptySet()) }
            LaunchedEffect(stories, prefs.storyNotificationsEnabled) {
                val others = stories.filter { it.authorUid != me.uid }
                if (seenStoryIds.isNotEmpty() && prefs.storyNotificationsEnabled) {
                    others.filter { it.id !in seenStoryIds }.forEach { st ->
                        com.example.data.media.NotificationHelper.showStoryNotification(
                            context = context,
                            authorName = st.authorDisplayName,
                            id = st.id.hashCode()
                        )
                    }
                }
                seenStoryIds = seenStoryIds + others.map { it.id }
            }

            val firestoreDb = remember(app) {
                FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
            }
            val presenceManager = remember(me.uid, firestoreDb) {
                RysalPresenceManager(
                    db = firestoreDb,
                    repo = vm.repo,
                    scope = scope,
                    currentUid = me.uid
                )
            }
            val peerPresenceMap by presenceManager.peerPresence.collectAsStateWithLifecycle()
            var isAppInForeground by remember { mutableStateOf(true) }
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner, presenceManager, me.privacyLastSeen) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            isAppInForeground = true
                            presenceManager.broadcastPresence(me, true)
                        }
                        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                            isAppInForeground = false
                            presenceManager.broadcastPresence(me, false)
                        }
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }
            val latestMe by androidx.compose.runtime.rememberUpdatedState(me)
            DisposableEffect(presenceManager) {
                onDispose {
                    presenceManager.broadcastPresence(latestMe, false)
                    presenceManager.dispose()
                }
            }
            // Periodic foreground heartbeat so stale beacons expire cleanly after 90s if process is killed
            LaunchedEffect(isAppInForeground, me.privacyLastSeen, presenceManager) {
                if (!isAppInForeground) return@LaunchedEffect
                while (true) {
                    presenceManager.broadcastPresence(me, true)
                    kotlinx.coroutines.delay(45_000L)
                }
            }
            LaunchedEffect(conversations, me.privacyLastSeen, isAppInForeground) {
                presenceManager.syncConversations(conversations, me, isAppInForeground)
            }

            val peerDirectory = remember(me.uid, firestoreDb) {
                RysalPeerDirectory(db = firestoreDb, scope = scope)
            }
            DisposableEffect(peerDirectory) {
                peerDirectory.startVerifiedListener()
                onDispose { peerDirectory.dispose() }
            }
            LaunchedEffect(ownerLock) {
                peerDirectory.syncOwnerLock(ownerLock)
            }
            LaunchedEffect(me.uid, me.username, conversations, contacts, requests, stories, ownerLock) {
                peerDirectory.syncKnownPeers(
                    myUid = me.uid,
                    myUsername = me.username,
                    conversations = conversations,
                    contacts = contacts,
                    requests = requests,
                    stories = stories
                )
            }
            var prevMyUsername by remember(me.uid) { mutableStateOf(me.username) }
            LaunchedEffect(me.username, me.displayName, me.avatarInline) {
                if (prevMyUsername.isNotBlank() && prevMyUsername != me.username) {
                    peerDirectory.evictUsername(prevMyUsername)
                }
                prevMyUsername = me.username
                if (me.username.isNotBlank()) {
                    peerDirectory.refreshSingleUsername(me.username)
                }
            }
            val peerDirState by peerDirectory.state.collectAsStateWithLifecycle()

            val callManager = remember(me.uid, firestoreDb) {
                RysalCallManager(
                    context = context,
                    db = firestoreDb,
                    scope = scope,
                    currentUid = me.uid,
                    onToast = { vm.notify(it) }
                )
            }
            DisposableEffect(callManager) {
                onDispose { callManager.dispose() }
            }
            LaunchedEffect(conversations) {
                callManager.syncDirectConversationListeners(conversations)
            }
            LaunchedEffect(prefs.turnServerUrl, prefs.turnUsername, prefs.turnCredential) {
                callManager.reconfigureIce(prefs.turnServerUrl, prefs.turnUsername, prefs.turnCredential)
            }
            val callState by callManager.state.collectAsStateWithLifecycle()
            val hasRemoteVideo by callManager.hasRemoteVideo.collectAsStateWithLifecycle()
            val iceProbeResult by callManager.probeResult.collectAsStateWithLifecycle()

            var pendingCallAction by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
            var pendingCallType by remember { mutableStateOf(CallType.AUDIO) }
            val callPermsLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val audioGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                val camGranted = pendingCallType != CallType.VIDEO ||
                    results[Manifest.permission.CAMERA] == true ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (audioGranted) {
                    if (pendingCallType == CallType.VIDEO && !camGranted) {
                        vm.notify(
                            if (prefs.language == "ar") "لم يتم منح صلاحية الكاميرا — سيتم متابعة المكالمة صوتيًا"
                            else "Camera permission denied — continuing as audio call"
                        )
                    }
                    pendingCallAction?.invoke(camGranted)
                } else {
                    vm.notify(if (prefs.language == "ar") "يجب منح صلاحية الميكروفون للمكالمات" else "Microphone permission is required for calls")
                }
                pendingCallAction = null
            }
            val runWithCallPermissions: (CallType, (cameraGranted: Boolean) -> Unit) -> Unit = { callType, action ->
                val required = buildList {
                    add(Manifest.permission.RECORD_AUDIO)
                    if (callType == CallType.VIDEO) add(Manifest.permission.CAMERA)
                }
                val missing = required.filter {
                    ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                }
                if (missing.isEmpty()) {
                    action(true)
                } else {
                    pendingCallType = callType
                    pendingCallAction = action
                    callPermsLauncher.launch(missing.toTypedArray())
                }
            }

            val startFriendCall: (String, String, CallType) -> Unit = { peerUid, peerName, callType ->
                runWithCallPermissions(callType) { camOk ->
                    val effectiveType = if (callType == CallType.VIDEO && !camOk) CallType.AUDIO else callType
                    val existingDm = conversations.firstOrNull {
                        it.conversationType == ConversationType.DIRECT && peerUid in it.memberUids
                    }
                    val friendEntry = contacts.firstOrNull { it.friendUid == peerUid }
                    when {
                        existingDm != null -> callManager.startOutgoingCall(me, existingDm.id, peerUid, peerName, effectiveType)
                        friendEntry != null -> vm.openDirectChat(me, friendEntry) { created ->
                            callManager.startOutgoingCall(me, created.id, peerUid, peerName, effectiveType)
                        }
                        else -> vm.notify(
                            if (prefs.language == "ar") "افتح محادثة مع الصديق أولاً قبل بدء الاتصال"
                            else "Open a chat with this contact first before calling"
                        )
                    }
                }
            }

            // Refresh open conversation metadata reactively
            val currentConv = remember(activeConversation?.id, conversations) {
                activeConversation?.let { open -> conversations.find { it.id == open.id } ?: open }
            }
            LaunchedEffect(currentConv?.id) {
                presenceManager.setOpenConversation(currentConv?.id)
            }

            Box(modifier = Modifier.fillMaxSize()) {
            when {
                // OWNER Dashboard is ONLY composed if BOTH server profile role == OWNER AND owner_lock.ownerUid == me.uid
                showOwnerPanel && isVerifiedOwner -> {
                    val adminVm: OwnerAdminViewModel = viewModel(
                        key = "owner_${me.uid}",
                        factory = viewModelFactory {
                            initializer { OwnerAdminViewModel(vm.socialRepo) }
                        }
                    )
                    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { _ ->
                        OwnerAdminDashboardScreen(
                            adminVm = adminVm,
                            ownerLock = ownerLock,
                            systemConfig = sysConfig,
                            ownerGroups = conversations.filter { it.conversationType == ConversationType.GROUP },
                            iceProbeResult = iceProbeResult,
                            turnUrlInitial = prefs.turnServerUrl,
                            turnUserInitial = prefs.turnUsername,
                            turnCredInitial = prefs.turnCredential,
                            onSaveTurnConfig = { url, user, cred ->
                                scope.launch {
                                    app.preferencesManager.setTurnConfig(url, user, cred)
                                    callManager.reconfigureIce(url, user, cred)
                                    vm.notify(
                                        if (url.isBlank()) "تمت العودة لوضع STUN P2P الافتراضي"
                                        else "تم حفظ وتفعيل إعداد TURN محليًا"
                                    )
                                }
                            },
                            onRunIceProbe = { callManager.runRealIceProbe() },
                            onNotify = { vm.notify(it) },
                            onBack = { showOwnerPanel = false }
                        )
                    }
                }
                showStarredMessages -> {
                    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { _ ->
                        StarredMessagesScreen(
                            starredItems = starredMessages,
                            currentUserId = me.uid,
                            onBack = { showStarredMessages = false },
                            onOpenMessage = { convId, msgId ->
                                val target = conversations.firstOrNull { it.id == convId }
                                if (target != null) {
                                    pendingScrollMessageId = msgId
                                    activeConversation = target
                                    showStarredMessages = false
                                } else {
                                    vm.notify("المحادثة غير متاحة حاليًا")
                                }
                            },
                            onUnstar = { item ->
                                vm.toggleStarMessage(item.conversationId, item.message)
                            }
                        )
                    }
                }
                currentConv != null -> {
                    val dmPeerUid = remember(currentConv.memberUids, me.uid) {
                        if (currentConv.conversationType == ConversationType.DIRECT) {
                            currentConv.memberUids.firstOrNull { it != me.uid }
                        } else null
                    }
                    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { _ ->
                        ChatRoomScreen(
                            vm = vm,
                            me = me,
                            conversation = currentConv,
                            allConversations = conversations,
                            onStartCall = { peerUid, peerName, callType ->
                                runWithCallPermissions(callType) { camOk ->
                                    val effectiveType = if (callType == CallType.VIDEO && !camOk) CallType.AUDIO else callType
                                    callManager.startOutgoingCall(me, currentConv.id, peerUid, peerName, effectiveType)
                                }
                            },
                            onBack = {
                                activeConversation = null
                                pendingScrollMessageId = null
                            },
                            peerPresence = dmPeerUid?.let { peerPresenceMap[it] },
                            peerDir = peerDirState,
                            prefs = prefs,
                            onSetChatMuteUntil = { untilMs ->
                                scope.launch { app.preferencesManager.setChatMutedUntil(currentConv.id, untilMs) }
                            },
                            onSetChatToneUri = { toneUri ->
                                scope.launch { app.preferencesManager.setChatToneUri(currentConv.id, toneUri) }
                            },
                            initialScrollToMessageId = pendingScrollMessageId
                        )
                    }
                }
                else -> {
                                            val navItems = listOf(
                                                QuadNav(strings.tabChats, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_chats"),
                                                QuadNav(strings.tabStories, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_stories"),
                                                QuadNav(strings.tabCalls, Icons.Rounded.Call, Icons.Outlined.Call, "nav_calls"),
                                                QuadNav(strings.tabContacts, Icons.Rounded.People, Icons.Outlined.PeopleOutline, "nav_contacts"),
                                                QuadNav(strings.tabSettings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
                                            )
                                            val rysal = com.example.ui.theme.LocalRysalColors.current

                                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                                val wideScreen = maxWidth >= 700.dp
                                                Scaffold(
                                                    snackbarHost = { SnackbarHost(snackbarHostState) },
                                                    bottomBar = {
                                                        if (!wideScreen) {
                                                            Column(modifier = Modifier.background(rysal.headerBarBg)) {
                                                                androidx.compose.material3.HorizontalDivider(
                                                                    thickness = 0.6.dp,
                                                                    color = rysal.dividerSubtle
                                                                )
                                                                NavigationBar(
                                                                    containerColor = rysal.headerBarBg,
                                                                    tonalElevation = 0.dp,
                                                                    modifier = Modifier.navigationBarsPadding()
                                                                ) {
                                                                    navItems.forEachIndexed { idx, item ->
                                                                        val isSelected = selectedTab == idx
                                                                        NavigationBarItem(
                                                                            selected = isSelected,
                                                                            onClick = { selectedTab = idx },
                                                                            icon = {
                                                                                if (idx == 0 && totalUnreadCount > 0L) {
                                                                                    Box {
                                                                                        Icon(
                                                                                            imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                                                                            contentDescription = item.label
                                                                                        )
                                                                                        UnreadBadgePill(
                                                                                            count = totalUnreadCount,
                                                                                            modifier = Modifier
                                                                                                .align(Alignment.TopEnd)
                                                                                                .testTag("nav_chats_unread_badge")
                                                                                        )
                                                                                    }
                                                                                } else {
                                                                                    Icon(
                                                                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                                                                        contentDescription = item.label
                                                                                    )
                                                                                }
                                                                            },
                                                                            label = {
                                                                                Text(
                                                                                    item.label,
                                                                                    maxLines = 1,
                                                                                    fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium
                                                                                )
                                                                            },
                                                                            modifier = Modifier.testTag(item.tag),
                                                                            colors = NavigationBarItemDefaults.colors(
                                                                                selectedIconColor = rysal.accentStrong,
                                                                                selectedTextColor = rysal.accentStrong,
                                                                                unselectedIconColor = rysal.bubbleMeta,
                                                                                unselectedTextColor = rysal.bubbleMeta,
                                                                                indicatorColor = rysal.accentSoftBg
                                                                            )
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                ) { padding ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(rysal.headerBarBg)
                                                            .statusBarsPadding()
                                                            .background(MaterialTheme.colorScheme.background)
                                                            .padding(padding)
                                                    ) {
                                                        if (wideScreen) {
                                                            NavigationRail(containerColor = rysal.headerBarBg) {
                                                                navItems.forEachIndexed { idx, item ->
                                                                    val isSelected = selectedTab == idx
                                                                    NavigationRailItem(
                                                                        selected = isSelected,
                                                                        onClick = { selectedTab = idx },
                                                                        icon = {
                                                                            if (idx == 0 && totalUnreadCount > 0L) {
                                                                                Box {
                                                                                    Icon(
                                                                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                                                                        contentDescription = item.label
                                                                                    )
                                                                                    UnreadBadgePill(
                                                                                        count = totalUnreadCount,
                                                                                        modifier = Modifier.align(Alignment.TopEnd)
                                                                                    )
                                                                                }
                                                                            } else {
                                                                                Icon(
                                                                                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                                                                    contentDescription = item.label
                                                                                )
                                                                            }
                                                                        },
                                                                        label = { Text(item.label) },
                                                                        modifier = Modifier.testTag(item.tag)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                                                            androidx.compose.animation.AnimatedContent(
                                                                targetState = selectedTab,
                                                                transitionSpec = {
                                                                    androidx.compose.animation.fadeIn(
                                                                        androidx.compose.animation.core.tween(180)
                                                                    ) togetherWith androidx.compose.animation.fadeOut(
                                                                        androidx.compose.animation.core.tween(140)
                                                                    )
                                                                },
                                                                label = "mainTabTransition"
                                                            ) { tab ->
                                                                when (tab) {
                                                                    0 -> ChatsListScreen(
                                                                        me = me,
                                                                        conversations = conversations,
                                                                        contacts = contacts,
                                                                        systemConfig = sysConfig,
                                                                        isVerifiedOwner = isVerifiedOwner,
                                                                        onOpenConversation = { activeConversation = it },
                                                                        onToggleFlag = { c, field -> vm.toggleConvFlag(c, field) },
                                                                        onCreateGroup = { t, d, members ->
                                                                            vm.createGroup(me, t, d, members) { created -> activeConversation = created }
                                                                        },
                                                                        onFlushQueue = { vm.flushPendingQueue() },
                                                                        onGoToContacts = { selectedTab = 3 },
                                                                        onQuickToggleTheme = {
                                                                            val next = if (prefs.themeMode == com.example.data.local.ThemeMode.WARM_LIGHT)
                                                                                com.example.data.local.ThemeMode.OBSIDIAN_GOLD
                                                                            else com.example.data.local.ThemeMode.WARM_LIGHT
                                                                            onSetTheme(next)
                                                                        },
                                                                        peerPresence = peerPresenceMap,
                                                                        peerDir = peerDirState,
                                                                        drafts = drafts,
                                                                        pendingRequestsCount = requests.count { it.toUid == me.uid && it.statusEnum == com.example.data.model.FriendRequestStatus.PENDING },
                                                                        newStoriesCount = stories.count { it.authorUid != me.uid && !it.archived && !it.isExpired() && (it.createdAt?.toDate()?.time ?: 0L) > prevOpenedMs },
                                                                        missedCallsCount = callLogs.count { it.callerUid != me.uid && it.status == "MISSED" && (it.createdAt?.toDate()?.time ?: 0L) > prevOpenedMs },
                                                                        chatMutedUntilMs = prefs.chatMutedUntilMs,
                                                                        onOpenStarred = { showStarredMessages = true }
                                                                    )
                                                                    1 -> StoriesScreen(
                                                                        me = me,
                                                                        stories = stories,
                                                                        contacts = contacts,
                                                                        onPostStory = { cap, img, bg, hidden -> vm.postStory(me, cap, img, bg, hidden) },
                                                                        onViewStory = { vm.markStoryViewed(it) },
                                                                        onArchiveStory = { id, arch -> vm.archiveStory(id, arch) },
                                                                        onDeleteStory = { vm.deleteStory(it) },
                                                                        peerDir = peerDirState
                                                                    )
                                                                    2 -> CallsScreen(
                                                                        me = me,
                                                                        callLogs = callLogs,
                                                                        friends = contacts,
                                                                        iceModeLabel = callManager.iceConfig.summaryLabel,
                                                                        hasTurnRelay = callManager.iceConfig.hasTurnRelay,
                                                                        onCallFriend = startFriendCall,
                                                                        peerDir = peerDirState
                                                                    )
                                                                    3 -> ContactsScreen(
                                                                        me = me,
                                                                        contacts = contacts,
                                                                        requests = requests,
                                                                        searchLoading = searchLoading,
                                                                        searchResult = searchResult,
                                                                        searchMessage = searchMessage,
                                                                        onSearchExact = { vm.searchExactUsername(it) },
                                                                        onSendRequest = { vm.sendFriendRequest(me, it) },
                                                                        onRespondRequest = { r, ok -> vm.respondRequest(r, ok) },
                                                                        onOpenChat = { friend -> vm.openDirectChat(me, friend) { activeConversation = it } },
                                                                        onToggleBlock = { vm.toggleBlock(it) },
                                                                        onUnfriend = { vm.unfriend(it) },
                                                                        peerDir = peerDirState,
                                                                        onCancelRequest = { vm.cancelFriendRequest(it) },
                                                                        busyActionIds = busyFriendActionIds,
                                                                        onClearSearch = { vm.clearSearch() }
                                                                    )
                                                                    4 -> SettingsScreen(
                                                                        me = me,
                                                                        isVerifiedOwner = isVerifiedOwner,
                                                                        isBlueVerified = peerDirState.isVerified(me.uid, me.username),
                                                                        prefs = prefs,
                                                                        sessions = sessions,
                                                                        activeReleases = releases,
                                                                        currentVersionCode = vm.appVersionCode,
                                                                        onUpdateProfile = { n, b, av -> vm.updateProfile(n, b, me.username, av) },
                                                                        onUpdatePrivacy = { l, p, s -> vm.updatePrivacy(l, p, s) },
                                                                        onChangeTheme = onSetTheme,
                                                                        onChangeLanguage = onSetLanguage,
                                                                        onRevokeOtherSessions = { vm.revokeOtherSessions(prefs.sessionId) },
                                                                        onOpenOwnerPanel = { if (isVerifiedOwner) showOwnerPanel = true },
                                                                        onSignOut = doSignOut,
                                                                        contacts = contacts,
                                                                        onUpdateAdvancedPrivacy = { ls, lsAllow, ph, phAllow, st, stAllow, msgP, grpP, showHist ->
                                                                            vm.updateAdvancedPrivacy(ls, lsAllow, ph, phAllow, st, stAllow, msgP, grpP, showHist)
                                                                        },
                                                                        onRevokeSingleSession = { sid -> vm.revokeSingleSession(sid) },
                                                                        onToggleNotificationCategory = { cat, en ->
                                                                            scope.launch {
                                                                                when (cat) {
                                                                                    "messages" -> app.preferencesManager.setNotificationsEnabled(en)
                                                                                    "replies" -> app.preferencesManager.setReplyNotifications(en)
                                                                                    "reactions" -> app.preferencesManager.setReactionNotifications(en)
                                                                                    "friends" -> app.preferencesManager.setFriendNotifications(en)
                                                                                    "stories" -> app.preferencesManager.setStoryNotifications(en)
                                                                                }
                                                                            }
                                                                        },
                                                                        onToggleCompressImages = { en -> scope.launch { app.preferencesManager.setCompressImagesForDataSaver(en) } },
                                                                        onToggleLowDataMode = { en -> scope.launch { app.preferencesManager.setLowDataMode(en) } },
                                                                        onToggleQuickReplies = { en -> scope.launch { app.preferencesManager.setQuickRepliesEnabled(en) } },
                                                                        onExportEncryptedBackup = { pass ->
                                                                            vm.phase2Repo?.exportEncryptedBackup(pass, me.username)
                                                                                ?: Result.failure(IllegalStateException("غير متاح"))
                                                                        },
                                                                        onImportEncryptedBackup = { pass, json ->
                                                                            val res = vm.phase2Repo?.importEncryptedBackup(pass, json)
                                                                                ?: Result.failure(IllegalStateException("غير متاح"))
                                                                            res.map { p -> "تمت استعادة ${p.conversations.size} محادثة و${p.messages.size} رسالة و${p.drafts.size} مسودة" }
                                                                        },
                                                                        onNotify = { vm.notify(it) },
                                                                        profileOwnerUid = me.uid,
                                                                        onChangeUsername = { newU -> vm.changeUsername(newU) },
                                                                        starredCount = starredMessages.size,
                                                                        onOpenStarred = { showStarredMessages = true },
                                                                        allReminders = allReminders,
                                                                        onCancelReminder = { id -> vm.deleteReminder(context, id) },
                                                                        onToggleReduceMotion = { en -> scope.launch { app.preferencesManager.setReduceMotion(en) } },
                                                                        onToggleChatSounds = { en -> scope.launch { app.preferencesManager.setChatSoundsEnabled(en) } },
                                                                        onToggleReactionEffects = { en -> scope.launch { app.preferencesManager.setReactionEffectsEnabled(en) } },
                                                                        onToggleShowTypingIndicator = { en -> scope.launch { app.preferencesManager.setShowTypingIndicator(en) } }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                }
            }
            CallScreenOverlay(
                state = callState,
                hasRemoteVideo = hasRemoteVideo,
                eglBaseContextProvider = { callManager.eglBaseContext },
                onAccept = {
                    runWithCallPermissions(callState.callType) { camOk ->
                        callManager.acceptIncomingCall(me, audioOnlyFallback = callState.callType == CallType.VIDEO && !camOk)
                    }
                },
                onReject = { callManager.rejectIncomingCall(me) },
                onHangUp = { callManager.hangUp() },
                onRetry = {
                    runWithCallPermissions(callState.callType) {
                        callManager.retryLastFailedCall(me)
                    }
                },
                onToggleMute = { callManager.toggleMute() },
                onToggleSpeaker = { callManager.toggleSpeaker() },
                onToggleCamera = { callManager.toggleCamera() },
                onSwitchCamera = { callManager.switchCamera() },
                onAttachLocalRenderer = { callManager.attachLocalRenderer(it) },
                onAttachRemoteRenderer = { callManager.attachRemoteRenderer(it) },
                peerAvatarBase64 = peerDirState.avatarFor(callState.peerUid),
                peerIsOwner = peerDirState.isOriginalOwner(callState.peerUid),
                onSelectVideoQuality = { q ->
                    callManager.setVideoQuality(q)
                    scope.launch { app.preferencesManager.setCallVideoQuality(q) }
                },
                onSelectVirtualBackdrop = { bd ->
                    callManager.setVirtualBackdrop(bd)
                    scope.launch { app.preferencesManager.setCallVirtualBackdrop(bd) }
                },
                onToggleNoiseSuppression = {
                    callManager.toggleNoiseSuppression()
                    scope.launch { app.preferencesManager.setCallNoiseSuppression(!callState.noiseSuppressionEnabled) }
                },
                selectedTranslateLang = prefs.callTranslateLang,
                onSelectTranslateLang = { lang ->
                    scope.launch { app.preferencesManager.setCallTranslateLang(lang) }
                }
            )
            }
        }
        else -> {
            SuspendedAccountScreen(
                reason = (profileState as? UiState.Error)?.message ?: "تعذّر الاتصال بقاعدة البيانات.",
                onSignOut = doSignOut
            )
        }
    }
}

private data class QuadNav(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)
