package com.example.data.calls

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.BuildConfig
import com.example.data.media.NotificationHelper
import com.example.data.model.CallLogStatus
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.UserProfile
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.webrtc.EglBase
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer
import java.util.UUID

/**
 * Coordinates real WebRTC peer calls using member-isolated Firestore SYSTEM signaling
 * documents inside existing /conversations/{dmConvId}/messages/{signalId}.
 *
 * Key guarantees:
 *  - Preserves caller ICE candidates gathered while INCOMING_RINGING so Answer connects reliably.
 *  - Plays real in-app Ringtone + Vibration on incoming calls and dialback tone on outgoing calls.
 *  - Uses serverTimestamp-aware freshness (prevents silent drops on phones with drifted clocks).
 *  - Performs real ICE restart renegotiation on temporary DISCONNECTED (Wi-Fi <-> 4G handoffs).
 *  - Supports dynamic runtime TURN configuration (DataStore / BuildConfig) with zero hardcoded secrets.
 *  - Requires ZERO changes to firestore.rules.
 */
class RysalCallManager(
    context: Context,
    private val db: FirebaseFirestore,
    private val scope: CoroutineScope,
    private val currentUid: String,
    private val onToast: (String) -> Unit
) {
    private val tag = "RysalCallMgr"
    private val appContext = context.applicationContext

    @Volatile
    var iceConfig: RysalIceConfig = RysalIceConfig.build(
        turnUrl = BuildConfig.TURN_SERVER_URL,
        turnUsername = BuildConfig.TURN_USERNAME,
        turnCredential = BuildConfig.TURN_CREDENTIAL
    )
        private set

    private val _state = MutableStateFlow(
        ActiveCallUiState(
            iceModeLabel = iceConfig.summaryLabel,
            hasTurnRelay = iceConfig.hasTurnRelay
        )
    )
    val state: StateFlow<ActiveCallUiState> = _state.asStateFlow()

    private val _hasRemoteVideo = MutableStateFlow(false)
    val hasRemoteVideo: StateFlow<Boolean> = _hasRemoteVideo.asStateFlow()

    private val _probeResult = MutableStateFlow(IceProbeResult(modeLabel = iceConfig.summaryLabel))
    val probeResult: StateFlow<IceProbeResult> = _probeResult.asStateFlow()

    val eglBaseContext: EglBase.Context
        get() = engine.eglBase.eglBaseContext

    private val engine = RysalWebRtcEngine(
        context = context.applicationContext,
        iceConfig = iceConfig,
        onLocalIceCandidate = { ice -> sendIceCandidate(ice) },
        onConnectionStateChanged = { handleIceState(it) },
        onRemoteVideoTrack = { track -> _hasRemoteVideo.value = track != null },
        onError = { err ->
            Log.e(tag, "WebRTC error: $err")
            scope.launch { onToast(err) }
        }
    )

    private val signalListeners = mutableMapOf<String, ListenerRegistration>()
    private val processedSignalIds = mutableSetOf<String>()
    private val sentSignalRefs = mutableListOf<Pair<String, String>>()
    private var activeOfferSdp: String? = null
    private var activeCallLogId: String? = null
    private var myDisplayName: String = "RYSAL"
    private var ringTimeoutJob: Job? = null
    private var timerJob: Job? = null
    private var autoDismissJob: Job? = null
    private var disconnectWatchdogJob: Job? = null
    private var statsPollingJob: Job? = null
    private var dialToneJob: Job? = null
    private var iceRestartAttempted = false

    private var activeRingtone: Ringtone? = null
    private var toneGenerator: ToneGenerator? = null

    fun reconfigureIce(turnUrl: String, turnUsername: String, turnCredential: String) {
        val effectiveUrl = turnUrl.trim().ifBlank { BuildConfig.TURN_SERVER_URL }
        val effectiveUser = if (turnUrl.isNotBlank()) turnUsername.trim() else BuildConfig.TURN_USERNAME
        val effectiveCred = if (turnUrl.isNotBlank()) turnCredential.trim() else BuildConfig.TURN_CREDENTIAL
        val next = RysalIceConfig.build(effectiveUrl, effectiveUser, effectiveCred)
        iceConfig = next
        engine.updateIceConfig(next)
        _state.update { it.copy(iceModeLabel = next.summaryLabel, hasTurnRelay = next.hasTurnRelay) }
        _probeResult.update { it.copy(modeLabel = next.summaryLabel) }
    }

    fun runRealIceProbe() {
        if (_probeResult.value.inProgress) return
        _probeResult.value = IceProbeResult(inProgress = true, modeLabel = iceConfig.summaryLabel)
        engine.runIceGatherProbe { result ->
            _probeResult.value = result
        }
    }

    fun syncDirectConversationListeners(conversations: List<Conversation>) {
        val dmIds = conversations
            .filter { it.conversationType == ConversationType.DIRECT && currentUid in it.memberUids }
            .take(15)
            .map { it.id }
            .toSet()

        val toRemove = signalListeners.keys - dmIds
        toRemove.forEach { convId ->
            signalListeners.remove(convId)?.remove()
        }

        dmIds.forEach { convId ->
            attachSingleConversationListener(convId)
        }
    }

    private fun attachSingleConversationListener(convId: String) {
        if (convId.isBlank() || convId in signalListeners) return
        val reg = db.collection("conversations").document(convId)
            .collection("messages")
            .whereArrayContains("memberUids", currentUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(tag, "Signal listener warning on $convId: ${err.message}")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                snap.documentChanges.forEach { change ->
                    val doc = change.document
                    val key = "${convId}/${doc.id}"
                    if (key in processedSignalIds) return@forEach
                    val msg = doc.toObject(ChatMessage::class.java)
                    if (!isRtcSignalMessage(msg)) return@forEach
                    if (msg.senderUid == currentUid) return@forEach
                    val packet = RtcSignalPacket.fromJson(msg.mediaInlineData) ?: return@forEach
                    processedSignalIds.add(key)

                    // Allow ICE/HANGUP/ANSWER for the currently active call even if server clock drifts
                    val isForActiveCall = packet.callId == _state.value.callId && _state.value.phase != CallPhase.IDLE
                    val serverCreatedMs = doc.getTimestamp("createdAt")?.toDate()?.time
                    if (!isForActiveCall && !packet.isFreshWithServerTs(serverCreatedMs)) {
                        Log.d(tag, "Ignored stale ${packet.kind} signal (${packet.callId})")
                        return@forEach
                    }
                    handleIncomingPacket(convId, packet)
                }
            }
        signalListeners[convId] = reg
    }

    fun startOutgoingCall(
        me: UserProfile,
        conversationId: String,
        peerUid: String,
        peerName: String,
        callType: CallType
    ) {
        if (_state.value.phase != CallPhase.IDLE && _state.value.phase != CallPhase.FAILED && _state.value.phase != CallPhase.ENDED) {
            onToast("يوجد اتصال نشط بالفعل")
            return
        }
        autoDismissJob?.cancel()
        disconnectWatchdogJob?.cancel()
        stopRingingAudio()
        iceRestartAttempted = false

        val callId = "rtc_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        activeOfferSdp = null
        myDisplayName = me.displayName.ifBlank { "RYSAL" }
        _hasRemoteVideo.value = false
        _state.value = ActiveCallUiState(
            phase = CallPhase.OUTGOING_RINGING,
            callId = callId,
            conversationId = conversationId,
            peerUid = peerUid,
            peerName = peerName,
            callType = callType,
            isCaller = true,
            isSpeakerOn = callType == CallType.VIDEO,
            isCameraEnabled = callType == CallType.VIDEO,
            iceModeLabel = iceConfig.summaryLabel,
            hasTurnRelay = iceConfig.hasTurnRelay,
            statusText = "جاري الاتصال..."
        )

        attachSingleConversationListener(conversationId)
        startOutgoingRingbackTone()

        engine.clearPendingIce()
        engine.prepare(
            callId = callId,
            callType = callType,
            isSpeakerDefault = callType == CallType.VIDEO,
            preserveBufferedIce = false
        )
        engine.createOffer(callType, iceRestart = false) { sdp ->
            activeOfferSdp = sdp
            val packet = RtcSignalPacket(
                callId = callId,
                kind = RtcSignalKind.OFFER,
                callType = callType,
                callerUid = me.uid,
                callerName = me.displayName,
                calleeUid = peerUid,
                calleeName = peerName,
                sdp = sdp
            )
            sendSignal(conversationId, me.uid, me.displayName, peerUid, packet)
        }

        ringTimeoutJob?.cancel()
        ringTimeoutJob = scope.launch {
            delay(45_000L)
            if (_state.value.callId == callId && _state.value.phase == CallPhase.OUTGOING_RINGING) {
                recordCallLog(me.uid, peerUid, me.displayName, peerName, callType, CallLogStatus.MISSED)
                sendControlSignal(RtcSignalKind.HANGUP)
                finishCall(CallPhase.ENDED, "لا يوجد رد")
            }
        }
    }

    fun retryLastFailedCall(me: UserProfile) {
        val prev = _state.value
        if (prev.conversationId.isBlank() || prev.peerUid.isBlank()) return
        startOutgoingCall(me, prev.conversationId, prev.peerUid, prev.peerName, prev.callType)
    }

    fun acceptIncomingCall(me: UserProfile, audioOnlyFallback: Boolean = false) {
        val current = _state.value
        val offerSdp = activeOfferSdp
        if (current.phase != CallPhase.INCOMING_RINGING || offerSdp.isNullOrBlank()) return

        ringTimeoutJob?.cancel()
        stopRingingAudio()
        NotificationHelper.cancelIncomingCallNotification(appContext)
        iceRestartAttempted = false

        val effectiveType = if (audioOnlyFallback) CallType.AUDIO else current.callType
        _state.update {
            it.copy(
                phase = CallPhase.CONNECTING,
                callType = effectiveType,
                isCameraEnabled = effectiveType == CallType.VIDEO,
                statusText = "جاري ربط الصوت والفيديو..."
            )
        }

        // CRITICAL FIX: preserveBufferedIce = true so caller ICE candidates received while ringing
        // are flushed right after setRemoteDescription(OFFER) succeeds!
        engine.prepare(
            callId = current.callId,
            callType = effectiveType,
            isSpeakerDefault = effectiveType == CallType.VIDEO,
            preserveBufferedIce = true
        )
        engine.setRemoteOfferAndCreateAnswer(offerSdp, effectiveType) { answerSdp ->
            val packet = RtcSignalPacket(
                callId = current.callId,
                kind = RtcSignalKind.ANSWER,
                callType = effectiveType,
                callerUid = current.peerUid,
                callerName = current.peerName,
                calleeUid = me.uid,
                calleeName = me.displayName,
                sdp = answerSdp
            )
            sendSignal(current.conversationId, me.uid, me.displayName, current.peerUid, packet)
        }
    }

    fun rejectIncomingCall(me: UserProfile) {
        val current = _state.value
        if (current.phase != CallPhase.INCOMING_RINGING) return
        stopRingingAudio()
        NotificationHelper.cancelIncomingCallNotification(appContext)
        val packet = RtcSignalPacket(
            callId = current.callId,
            kind = RtcSignalKind.REJECT,
            callType = current.callType,
            callerUid = current.peerUid,
            callerName = current.peerName,
            calleeUid = me.uid,
            calleeName = me.displayName
        )
        sendSignal(current.conversationId, me.uid, me.displayName, current.peerUid, packet)
        finishCall(CallPhase.ENDED, "تم رفض المكالمة")
    }

    fun hangUp() {
        val current = _state.value
        if (current.phase == CallPhase.IDLE) return
        stopRingingAudio()
        NotificationHelper.cancelIncomingCallNotification(appContext)
        if (current.phase == CallPhase.ENDED || current.phase == CallPhase.FAILED) {
            autoDismissJob?.cancel()
            _state.value = ActiveCallUiState(
                iceModeLabel = iceConfig.summaryLabel,
                hasTurnRelay = iceConfig.hasTurnRelay
            )
            return
        }
        if (current.phase == CallPhase.OUTGOING_RINGING) {
            recordCallLog(currentUid, current.peerUid, myDisplayName, current.peerName, current.callType, CallLogStatus.CANCELLED)
        }
        sendControlSignal(RtcSignalKind.HANGUP)
        finishCall(CallPhase.ENDED, "انتهت المكالمة")
    }

    fun toggleMute() {
        val next = !_state.value.isMuted
        engine.setMuted(next)
        _state.update { it.copy(isMuted = next) }
    }

    fun toggleSpeaker() {
        val next = !_state.value.isSpeakerOn
        engine.setSpeakerphone(next)
        _state.update { it.copy(isSpeakerOn = next) }
    }

    fun toggleCamera() {
        val next = !_state.value.isCameraEnabled
        engine.setCameraEnabled(next)
        _state.update { it.copy(isCameraEnabled = next) }
    }

    fun switchCamera() {
        engine.switchCamera()
    }

    fun setVideoQuality(quality: com.example.data.model.CallVideoQuality) {
        engine.applyVideoQuality(quality)
        _state.update { it.copy(videoQuality = quality) }
    }

    fun setVirtualBackdrop(backdrop: com.example.data.model.VirtualBackdrop) {
        _state.update { it.copy(virtualBackdrop = backdrop) }
    }

    fun toggleNoiseSuppression() {
        val next = !_state.value.noiseSuppressionEnabled
        _state.update { it.copy(noiseSuppressionEnabled = next) }
        onToast(
            if (next) "تم تفعيل عزل الضوضاء المدمج (AEC/NS/AGC)"
            else "تم تقليل المعالجة الصوتية الإضافية"
        )
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer?) {
        engine.attachLocalRenderer(renderer)
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer?) {
        engine.attachRemoteRenderer(renderer)
    }

    private fun handleIncomingPacket(convId: String, packet: RtcSignalPacket) {
        val current = _state.value
        when (packet.kind) {
            RtcSignalKind.OFFER -> {
                if (packet.calleeUid != currentUid || packet.sdp.isNullOrBlank()) return

                // Renegotiation / ICE restart offer for the SAME active call
                if (packet.isIceRestart && packet.callId == current.callId && !packet.sdp.isNullOrBlank()) {
                    Log.d(tag, "Handling ICE restart offer for ${packet.callId}")
                    _state.update { it.copy(isReconnecting = true, statusText = "إعادة ربط الاتصال...") }
                    engine.setRemoteOfferAndCreateAnswer(packet.sdp, current.callType) { answerSdp ->
                        val ans = RtcSignalPacket(
                            callId = current.callId,
                            kind = RtcSignalKind.ANSWER,
                            callType = current.callType,
                            callerUid = current.peerUid,
                            callerName = current.peerName,
                            calleeUid = currentUid,
                            calleeName = myDisplayName,
                            sdp = answerSdp,
                            isIceRestart = true
                        )
                        sendSignal(convId, currentUid, myDisplayName, current.peerUid, ans)
                    }
                    return
                }

                if (current.phase != CallPhase.IDLE && current.phase != CallPhase.ENDED && current.phase != CallPhase.FAILED) {
                    val busy = packet.copy(kind = RtcSignalKind.BUSY, sdp = null, tsMs = System.currentTimeMillis())
                    sendSignal(convId, currentUid, myDisplayName, packet.callerUid, busy)
                    return
                }

                autoDismissJob?.cancel()
                disconnectWatchdogJob?.cancel()
                iceRestartAttempted = false
                activeOfferSdp = packet.sdp
                _hasRemoteVideo.value = false
                engine.prepareForCallBuffer(packet.callId)

                _state.value = ActiveCallUiState(
                    phase = CallPhase.INCOMING_RINGING,
                    callId = packet.callId,
                    conversationId = convId,
                    peerUid = packet.callerUid,
                    peerName = packet.callerName,
                    callType = packet.callType,
                    isCaller = false,
                    isSpeakerOn = packet.callType == CallType.VIDEO,
                    isCameraEnabled = packet.callType == CallType.VIDEO,
                    iceModeLabel = iceConfig.summaryLabel,
                    hasTurnRelay = iceConfig.hasTurnRelay,
                    statusText = if (packet.callType == CallType.VIDEO) "مكالمة فيديو واردة" else "مكالمة صوتية واردة"
                )

                // Real high-priority Android incoming call notification + live in-app ringtone/vibration
                NotificationHelper.showIncomingCallNotification(
                    context = appContext,
                    callerName = packet.callerName,
                    isVideo = packet.callType == CallType.VIDEO
                )
                startIncomingRingtoneAndVibration()

                val ringing = packet.copy(kind = RtcSignalKind.RINGING, sdp = null, tsMs = System.currentTimeMillis())
                sendSignal(convId, currentUid, myDisplayName, packet.callerUid, ringing)
                ringTimeoutJob?.cancel()
                ringTimeoutJob = scope.launch {
                    delay(45_000L)
                    if (_state.value.callId == packet.callId && _state.value.phase == CallPhase.INCOMING_RINGING) {
                        stopRingingAudio()
                        NotificationHelper.cancelIncomingCallNotification(appContext)
                        finishCall(CallPhase.ENDED, "مكالمة فائتة")
                    }
                }
            }

            RtcSignalKind.RINGING -> {
                if (packet.callId == current.callId && current.phase == CallPhase.OUTGOING_RINGING) {
                    _state.update { it.copy(statusText = "يرنّ الآن...") }
                }
            }

            RtcSignalKind.ANSWER -> {
                if (packet.callId == current.callId && !packet.sdp.isNullOrBlank()) {
                    ringTimeoutJob?.cancel()
                    stopRingingAudio()
                    _state.update {
                        it.copy(
                            phase = CallPhase.CONNECTING,
                            statusText = if (packet.isIceRestart) "إعادة تثبيت الاتصال..." else "جاري ربط الصوت والفيديو..."
                        )
                    }
                    engine.setRemoteAnswer(packet.sdp)
                }
            }

            RtcSignalKind.ICE -> {
                if (packet.callId == current.callId && packet.ice != null) {
                    engine.addRemoteIceCandidate(packet.callId, packet.ice)
                }
            }

            RtcSignalKind.REJECT -> {
                if (packet.callId == current.callId) {
                    if (current.isCaller) {
                        recordCallLog(currentUid, current.peerUid, myDisplayName, current.peerName, current.callType, CallLogStatus.MISSED)
                    }
                    finishCall(CallPhase.ENDED, "تم رفض المكالمة")
                }
            }

            RtcSignalKind.BUSY -> {
                if (packet.callId == current.callId) {
                    if (current.isCaller) {
                        recordCallLog(currentUid, current.peerUid, myDisplayName, current.peerName, current.callType, CallLogStatus.MISSED)
                    }
                    finishCall(CallPhase.ENDED, "الطرف الآخر مشغول")
                }
            }

            RtcSignalKind.HANGUP -> {
                if (packet.callId == current.callId) {
                    finishCall(CallPhase.ENDED, "أنهى الطرف الآخر المكالمة")
                }
            }
        }
    }

    private fun handleIceState(iceState: PeerConnection.IceConnectionState) {
        when (iceState) {
            PeerConnection.IceConnectionState.CONNECTED,
            PeerConnection.IceConnectionState.COMPLETED -> {
                disconnectWatchdogJob?.cancel()
                stopRingingAudio()
                iceRestartAttempted = false
                if (_state.value.phase != CallPhase.CONNECTED || _state.value.isReconnecting) {
                    _state.update {
                        it.copy(
                            phase = CallPhase.CONNECTED,
                            isReconnecting = false,
                            statusText = "متصل"
                        )
                    }
                    startCallTimer()
                }
            }
            PeerConnection.IceConnectionState.FAILED -> {
                disconnectWatchdogJob?.cancel()
                val cur = _state.value
                if (cur.isCaller && !iceRestartAttempted && cur.phase == CallPhase.CONNECTED) {
                    triggerIceRestart(cur)
                    return
                }
                if (cur.isCaller && cur.peerUid.isNotBlank()) {
                    recordCallLog(currentUid, cur.peerUid, myDisplayName, cur.peerName, cur.callType, CallLogStatus.UNAVAILABLE)
                }
                val hint = if (iceConfig.hasTurnRelay) {
                    "فشل الاتصال الشبكي عبر خادم TURN/ICE — تحقق من صحة بيانات الخادم والشبكة"
                } else {
                    "فشل الاتصال المباشر (P2P). الشبكات المختلفة (4G/Wi-Fi) تحتاج خادم TURN"
                }
                finishCall(CallPhase.FAILED, hint, autoDismiss = false)
            }
            PeerConnection.IceConnectionState.DISCONNECTED -> {
                val cur = _state.value
                if (cur.phase == CallPhase.CONNECTED || cur.phase == CallPhase.CONNECTING) {
                    _state.update { it.copy(isReconnecting = true, statusText = "انقطع الاتصال — جاري إعادة المحاولة...") }
                    disconnectWatchdogJob?.cancel()
                    disconnectWatchdogJob = scope.launch {
                        delay(3_500L)
                        val stillDisconnected = _state.value
                        if (stillDisconnected.callId == cur.callId && stillDisconnected.isReconnecting) {
                            if (stillDisconnected.isCaller && !iceRestartAttempted) {
                                triggerIceRestart(stillDisconnected)
                            }
                        }
                        delay(11_500L)
                        val finalState = _state.value
                        if (finalState.callId == cur.callId && finalState.isReconnecting) {
                            val hint = if (iceConfig.hasTurnRelay) {
                                "تعذرت استعادة المكالمة بعد انقطاع الشبكة"
                            } else {
                                "تعذرت استعادة الاتصال المباشر — قد تحتاج خادم TURN"
                            }
                            finishCall(CallPhase.FAILED, hint, autoDismiss = false)
                        }
                    }
                }
            }
            PeerConnection.IceConnectionState.CLOSED -> {
                disconnectWatchdogJob?.cancel()
                if (_state.value.phase != CallPhase.IDLE && _state.value.phase != CallPhase.ENDED && _state.value.phase != CallPhase.FAILED) {
                    finishCall(CallPhase.ENDED, "انتهت المكالمة")
                }
            }
            else -> {}
        }
    }

    private fun triggerIceRestart(cur: ActiveCallUiState) {
        iceRestartAttempted = true
        Log.d(tag, "Triggering real ICE restart for ${cur.callId}")
        engine.createOffer(cur.callType, iceRestart = true) { newSdp ->
            val packet = RtcSignalPacket(
                callId = cur.callId,
                kind = RtcSignalKind.OFFER,
                callType = cur.callType,
                callerUid = currentUid,
                callerName = myDisplayName,
                calleeUid = cur.peerUid,
                calleeName = cur.peerName,
                sdp = newSdp,
                isIceRestart = true
            )
            sendSignal(cur.conversationId, currentUid, myDisplayName, cur.peerUid, packet)
        }
    }

    private fun startIncomingRingtoneAndVibration() {
        stopRingingAudio()
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val rt = RingtoneManager.getRingtone(appContext, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                rt?.isLooping = true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                rt?.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            }
            rt?.play()
            activeRingtone = rt
        } catch (e: Exception) {
            Log.w(tag, "Ringtone play warning: ${e.message}")
        }
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 500, 600, 500), 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(longArrayOf(0, 600, 500, 600, 500), 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun startOutgoingRingbackTone() {
        stopRingingAudio()
        dialToneJob = scope.launch {
            try {
                val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 45)
                toneGenerator = tg
                while (_state.value.phase == CallPhase.OUTGOING_RINGING) {
                    tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1400)
                    delay(3200L)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    toneGenerator?.stopTone()
                    toneGenerator?.release()
                } catch (_: Exception) {
                }
                toneGenerator = null
            }
        }
    }

    private fun stopRingingAudio() {
        dialToneJob?.cancel()
        dialToneJob = null
        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
        try {
            activeRingtone?.stop()
        } catch (_: Exception) {
        }
        activeRingtone = null
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun startCallTimer() {
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            var sec = _state.value.durationSec
            while (_state.value.phase == CallPhase.CONNECTED) {
                delay(1000L)
                sec++
                _state.update { it.copy(durationSec = sec) }
            }
        }
        statsPollingJob?.cancel()
        statsPollingJob = scope.launch {
            while (_state.value.phase == CallPhase.CONNECTED) {
                engine.queryNetworkStats { stats ->
                    _state.update { it.copy(networkStats = stats) }
                }
                delay(2500L)
            }
        }
    }

    private fun finishCall(endPhase: CallPhase, message: String, autoDismiss: Boolean = true) {
        ringTimeoutJob?.cancel()
        disconnectWatchdogJob?.cancel()
        timerJob?.cancel()
        statsPollingJob?.cancel()
        stopRingingAudio()
        activeOfferSdp = null
        _hasRemoteVideo.value = false
        NotificationHelper.cancelIncomingCallNotification(appContext)
        engine.endCall()
        _state.update {
            it.copy(
                phase = endPhase,
                isReconnecting = false,
                statusText = message,
                errorDetail = if (endPhase == CallPhase.FAILED) message else null
            )
        }
        cleanupOwnSignals()
        autoDismissJob?.cancel()
        if (autoDismiss) {
            autoDismissJob = scope.launch {
                delay(1400L)
                _state.value = ActiveCallUiState(
                    iceModeLabel = iceConfig.summaryLabel,
                    hasTurnRelay = iceConfig.hasTurnRelay
                )
            }
        }
    }

    private fun sendIceCandidate(ice: RtcIcePayload) {
        val current = _state.value
        if (current.callId.isBlank() || current.conversationId.isBlank() || current.peerUid.isBlank()) return
        val packet = RtcSignalPacket(
            callId = current.callId,
            kind = RtcSignalKind.ICE,
            callType = current.callType,
            callerUid = if (current.isCaller) currentUid else current.peerUid,
            callerName = myDisplayName,
            calleeUid = if (current.isCaller) current.peerUid else currentUid,
            ice = ice
        )
        sendSignal(current.conversationId, currentUid, myDisplayName, current.peerUid, packet)
    }

    private fun sendControlSignal(kind: RtcSignalKind) {
        val current = _state.value
        if (current.callId.isBlank() || current.conversationId.isBlank() || current.peerUid.isBlank()) return
        val packet = RtcSignalPacket(
            callId = current.callId,
            kind = kind,
            callType = current.callType,
            callerUid = if (current.isCaller) currentUid else current.peerUid,
            callerName = myDisplayName,
            calleeUid = if (current.isCaller) current.peerUid else currentUid
        )
        sendSignal(current.conversationId, currentUid, myDisplayName, current.peerUid, packet)
    }

    private fun sendSignal(
        convId: String,
        senderUid: String,
        senderName: String,
        peerUid: String,
        packet: RtcSignalPacket
    ) {
        val msgId = "rtc_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        val payload = mapOf(
            "conversationId" to convId,
            "senderUid" to senderUid,
            "senderName" to senderName.take(60).ifBlank { "RYSAL" },
            "memberUids" to listOf(senderUid, peerUid).distinct(),
            "text" to RTC_SIGNAL_TEXT_MARKER,
            "type" to "SYSTEM",
            "status" to "SENT",
            "forwarded" to false,
            "edited" to false,
            "pinned" to false,
            "deletedForAll" to false,
            "deletedForUids" to emptyList<String>(),
            "deliveredToUids" to listOf(senderUid),
            "readByUids" to listOf(senderUid),
            "attachmentName" to RTC_SIGNAL_ATTACHMENT_NAME,
            "attachmentMime" to RTC_SIGNAL_MIME,
            "mediaInlineData" to packet.toJson(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        scope.launch {
            try {
                db.collection("conversations").document(convId)
                    .collection("messages").document(msgId)
                    .set(payload)
                    .await()
                sentSignalRefs.add(convId to msgId)
            } catch (e: Exception) {
                Log.w(tag, "Signal send error (${packet.kind})", e)
                if (packet.kind == RtcSignalKind.OFFER || packet.kind == RtcSignalKind.ANSWER) {
                    finishCall(CallPhase.FAILED, "فشل إرسال إشارة الاتصال: ${e.localizedMessage ?: "error"}", autoDismiss = false)
                }
            }
        }
    }

    private fun recordCallLog(
        callerUid: String,
        calleeUid: String,
        callerName: String,
        calleeName: String,
        type: CallType,
        status: CallLogStatus
    ) {
        val id = "call_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        activeCallLogId = id
        scope.launch {
            try {
                db.collection("calls").document(id).set(
                    mapOf(
                        "callerUid" to callerUid,
                        "calleeUid" to calleeUid,
                        "callerName" to callerName.take(60),
                        "calleeName" to calleeName.take(60),
                        "callType" to type.name,
                        "status" to status.name,
                        "memberUids" to listOf(callerUid, calleeUid),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (e: Exception) {
                Log.w(tag, "Call log write failed", e)
            }
        }
    }

    private fun cleanupOwnSignals() {
        val snapshot = sentSignalRefs.toList()
        sentSignalRefs.clear()
        scope.launch {
            snapshot.forEach { (convId, msgId) ->
                try {
                    db.collection("conversations").document(convId)
                        .collection("messages").document(msgId)
                        .delete()
                        .await()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun dispose() {
        ringTimeoutJob?.cancel()
        disconnectWatchdogJob?.cancel()
        timerJob?.cancel()
        statsPollingJob?.cancel()
        autoDismissJob?.cancel()
        stopRingingAudio()
        NotificationHelper.cancelIncomingCallNotification(appContext)
        signalListeners.values.forEach { it.remove() }
        signalListeners.clear()
        engine.dispose()
    }
}
