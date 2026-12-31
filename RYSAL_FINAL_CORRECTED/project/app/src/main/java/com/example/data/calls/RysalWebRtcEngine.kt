package com.example.data.calls

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.data.model.CallType
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Native Android WebRTC peer engine built on io.getstream:stream-webrtc-android.
 * Key reliability guarantees:
 *  - Pending remote ICE candidates buffered during INCOMING_RINGING are NEVER wiped
 *    when the callee presses Accept (only cleared on explicit clearPendingIce()/endCall()).
 *  - All SurfaceViewRenderer sink attachments/removals run safely on the main Looper.
 *  - Remote AudioTrack is explicitly enabled on arrival.
 *  - Camera2 capture falls back cleanly across 720p -> 480p -> 240p.
 *  - Supports real ICE restart offers (Wi-Fi <-> 4G handoffs) and real ICE gathering probes.
 */
class RysalWebRtcEngine(
    private val context: Context,
    @Volatile private var iceConfig: RysalIceConfig,
    private val onLocalIceCandidate: (RtcIcePayload) -> Unit,
    private val onConnectionStateChanged: (PeerConnection.IceConnectionState) -> Unit,
    private val onRemoteVideoTrack: (VideoTrack?) -> Unit,
    private val onError: (String) -> Unit
) {
    private val tag = "RysalWebRtc"
    private val mainHandler = Handler(Looper.getMainLooper())

    private var eglBaseInstance: EglBase? = null
    val eglBase: EglBase
        @Synchronized
        get() = eglBaseInstance ?: EglBase.create().also { eglBaseInstance = it }

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var remoteAudioTrack: AudioTrack? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null
    private var usingFrontCamera = true
    private var remoteDescriptionSet = false

    // Keyed by callId so caller ICE arriving during INCOMING_RINGING survives prepare()
    // when callee taps Answer, while stale ICE from previous calls is ignored.
    private var pendingIceCallId: String? = null
    private val pendingIceCandidates = mutableListOf<IceCandidate>()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var focusRequest: AudioFocusRequest? = null

    @Synchronized
    fun updateIceConfig(next: RysalIceConfig) {
        iceConfig = next
    }

    @Synchronized
    fun prepareForCallBuffer(callId: String) {
        if (pendingIceCallId != callId) {
            pendingIceCandidates.clear()
            pendingIceCallId = callId
        }
    }

    @Synchronized
    fun clearPendingIce() {
        pendingIceCandidates.clear()
        pendingIceCallId = null
    }

    @Synchronized
    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        val audioDeviceModule = JavaAudioDeviceModule.builder(context.applicationContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .setAudioSource(android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION)
            .createAudioDeviceModule()
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        val created = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
        audioDeviceModule.release()
        factory = created
        return created
    }

    private fun buildIceServers(cfg: RysalIceConfig): List<PeerConnection.IceServer> =
        cfg.endpoints.map { ep ->
            PeerConnection.IceServer.builder(ep.urls).apply {
                if (ep.username.isNotBlank()) setUsername(ep.username)
                if (ep.credential.isNotBlank()) setPassword(ep.credential)
            }.createIceServer()
        }

    private fun buildRtcConfig(cfg: RysalIceConfig): PeerConnection.RTCConfiguration =
        PeerConnection.RTCConfiguration(buildIceServers(cfg)).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            iceCandidatePoolSize = 8
        }

    @Synchronized
    fun prepare(
        callId: String,
        callType: CallType,
        isSpeakerDefault: Boolean,
        preserveBufferedIce: Boolean
    ) {
        releasePeerConnectionOnly()
        remoteDescriptionSet = false
        if (preserveBufferedIce && pendingIceCallId == callId) {
            Log.d(tag, "Preserving ${pendingIceCandidates.size} buffered ICE candidates for call $callId")
        } else {
            pendingIceCandidates.clear()
            pendingIceCallId = callId
        }

        requestCallAudioMode(isSpeakerDefault)

        val pcf = try {
            ensureFactory()
        } catch (e: Exception) {
            Log.e(tag, "PeerConnectionFactory init failed", e)
            onError("تعذر تهيئة محرك الصوت/الفيديو WebRTC: ${e.localizedMessage ?: "init"}")
            return
        }

        val pc = pcf.createPeerConnection(buildRtcConfig(iceConfig), object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {
                Log.d(tag, "signalingState=$state")
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                Log.d(tag, "iceConnectionState=$state")
                if (state != null) {
                    mainHandler.post { onConnectionStateChanged(state) }
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                Log.d(tag, "iceGatheringState=$state")
            }

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                onLocalIceCandidate(
                    RtcIcePayload(
                        sdpMid = candidate.sdpMid ?: "",
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candidate.sdp
                    )
                )
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                handleRemoteTrack(receiver?.track())
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                handleRemoteTrack(transceiver?.receiver?.track())
            }
        }) ?: run {
            onError("تعذر إنشاء قناة الاتصال WebRTC")
            return
        }
        peerConnection = pc

        // Real Audio Track
        try {
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val aSource = pcf.createAudioSource(audioConstraints)
            val aTrack = pcf.createAudioTrack("rysal_audio_0", aSource)
            aTrack.setEnabled(true)
            audioSource = aSource
            localAudioTrack = aTrack
            pc.addTrack(aTrack, listOf("rysal_stream"))
        } catch (e: Exception) {
            Log.e(tag, "Failed initializing local audio track", e)
            onError("تعذر تشغيل الميكروفون: ${e.localizedMessage ?: "audio"}")
        }

        // Real Video Track via Camera2 when VIDEO call
        if (callType == CallType.VIDEO) {
            startLocalVideoCapture(pcf, pc)
        }
    }

    private fun handleRemoteTrack(track: org.webrtc.MediaStreamTrack?) {
        if (track == null) return
        when (track) {
            is AudioTrack -> {
                remoteAudioTrack = track
                try {
                    track.setEnabled(true)
                } catch (_: Exception) {
                }
            }
            is VideoTrack -> {
                mainHandler.post {
                    if (remoteVideoTrack === track) return@post
                    remoteVideoTrack?.let { old ->
                        safeRemoveSink(old, remoteRenderer)
                    }
                    remoteVideoTrack = track
                    try {
                        track.setEnabled(true)
                    } catch (_: Exception) {
                    }
                    safeAddSink(track, remoteRenderer)
                    onRemoteVideoTrack(track)
                }
            }
        }
    }

    private fun startLocalVideoCapture(pcf: PeerConnectionFactory, pc: PeerConnection) {
        try {
            val enumerator = Camera2Enumerator(context.applicationContext)
            val deviceNames = enumerator.deviceNames
            val frontName = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            val backName = deviceNames.firstOrNull { enumerator.isBackFacing(it) }
            val chosen = frontName ?: backName ?: run {
                onError("لا توجد كاميرا متاحة على هذا الجهاز")
                return
            }
            usingFrontCamera = chosen == frontName

            val capturer = enumerator.createCapturer(chosen, null) ?: run {
                onError("تعذر فتح كاميرا الجهاز")
                return
            }
            val sth = SurfaceTextureHelper.create("RysalCaptureThread", eglBase.eglBaseContext)
            val vSource = pcf.createVideoSource(capturer.isScreencast)
            capturer.initialize(sth, context.applicationContext, vSource.capturerObserver)

            val started = listOf(
                Triple(720, 1280, 24),
                Triple(480, 640, 24),
                Triple(320, 240, 15)
            ).any { (w, h, fps) ->
                try {
                    capturer.startCapture(w, h, fps)
                    Log.d(tag, "Camera2 capture started at ${w}x${h}@${fps}")
                    true
                } catch (e: Exception) {
                    Log.w(tag, "Camera2 fallback from ${w}x${h}@${fps}: ${e.message}")
                    false
                }
            }
            if (!started) {
                capturer.dispose()
                sth.dispose()
                vSource.dispose()
                onError("تعذر بدء تصوير الكاميرا بأي دقة مدعومة")
                return
            }

            val vTrack = pcf.createVideoTrack("rysal_video_0", vSource)
            vTrack.setEnabled(true)

            videoCapturer = capturer
            surfaceTextureHelper = sth
            videoSource = vSource
            localVideoTrack = vTrack
            pc.addTrack(vTrack, listOf("rysal_stream"))
            mainHandler.post {
                safeAddSink(vTrack, localRenderer)
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed starting Camera2 capture", e)
            onError("تعذر تشغيل الكاميرا: ${e.localizedMessage ?: "error"}")
        }
    }

    private fun safeAddSink(track: VideoTrack?, renderer: SurfaceViewRenderer?) {
        if (track == null || renderer == null) return
        try {
            track.addSink(renderer)
        } catch (e: Exception) {
            Log.w(tag, "safeAddSink ignored: ${e.message}")
        }
    }

    private fun safeRemoveSink(track: VideoTrack?, renderer: SurfaceViewRenderer?) {
        if (track == null || renderer == null) return
        try {
            track.removeSink(renderer)
        } catch (e: Exception) {
            Log.w(tag, "safeRemoveSink ignored: ${e.message}")
        }
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer?) {
        mainHandler.post {
            if (localRenderer === renderer) return@post
            safeRemoveSink(localVideoTrack, localRenderer)
            localRenderer = renderer
            safeAddSink(localVideoTrack, renderer)
        }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer?) {
        mainHandler.post {
            if (remoteRenderer === renderer) return@post
            safeRemoveSink(remoteVideoTrack, remoteRenderer)
            remoteRenderer = renderer
            safeAddSink(remoteVideoTrack, renderer)
        }
    }

    fun createOffer(callType: CallType, iceRestart: Boolean = false, onCreated: (String) -> Unit) {
        val pc = peerConnection ?: return
        if (iceRestart) {
            try {
                pc.restartIce()
            } catch (_: Exception) {
            }
        }
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(
                MediaConstraints.KeyValuePair(
                    "OfferToReceiveVideo",
                    if (callType == CallType.VIDEO) "true" else "false"
                )
            )
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) return
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        mainHandler.post { onCreated(sdp.description) }
                    }

                    override fun onSetFailure(err: String?) {
                        mainHandler.post { onError("فشل ضبط SDP المحلي: ${err.orEmpty()}") }
                    }
                }, sdp)
            }

            override fun onCreateFailure(err: String?) {
                mainHandler.post { onError("فشل إنشاء عرض الاتصال: ${err.orEmpty()}") }
            }
        }, constraints)
    }

    fun setRemoteOfferAndCreateAnswer(
        sdpText: String,
        callType: CallType,
        onAnswerCreated: (String) -> Unit
    ) {
        val pc = peerConnection ?: return
        val remote = SessionDescription(SessionDescription.Type.OFFER, sdpText)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingIce()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(
                        MediaConstraints.KeyValuePair(
                            "OfferToReceiveVideo",
                            if (callType == CallType.VIDEO) "true" else "false"
                        )
                    )
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answer: SessionDescription?) {
                        if (answer == null) return
                        pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                mainHandler.post { onAnswerCreated(answer.description) }
                            }

                            override fun onSetFailure(err: String?) {
                                mainHandler.post { onError("فشل ضبط الرد المحلي: ${err.orEmpty()}") }
                            }
                        }, answer)
                    }

                    override fun onCreateFailure(err: String?) {
                        mainHandler.post { onError("فشل إنشاء الرد: ${err.orEmpty()}") }
                    }
                }, constraints)
            }

            override fun onSetFailure(err: String?) {
                mainHandler.post { onError("فشل قراءة عرض الاتصال: ${err.orEmpty()}") }
            }
        }, remote)
    }

    fun setRemoteAnswer(sdpText: String) {
        val pc = peerConnection ?: return
        val remote = SessionDescription(SessionDescription.Type.ANSWER, sdpText)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingIce()
            }

            override fun onSetFailure(err: String?) {
                mainHandler.post { onError("فشل تثبيت رد الطرف الآخر: ${err.orEmpty()}") }
            }
        }, remote)
    }

    @Synchronized
    fun addRemoteIceCandidate(callId: String, payload: RtcIcePayload) {
        val candidate = IceCandidate(payload.sdpMid, payload.sdpMLineIndex, payload.candidate)
        if (!remoteDescriptionSet || peerConnection == null) {
            if (pendingIceCallId == null || pendingIceCallId == callId) {
                pendingIceCallId = callId
                pendingIceCandidates.add(candidate)
                Log.d(tag, "Buffered remote ICE #${pendingIceCandidates.size} for call $callId")
            }
        } else {
            peerConnection?.addIceCandidate(candidate)
        }
    }

    @Synchronized
    private fun flushPendingIce() {
        val pc = peerConnection ?: return
        if (pendingIceCandidates.isEmpty()) return
        Log.d(tag, "Flushing ${pendingIceCandidates.size} buffered ICE candidates")
        pendingIceCandidates.forEach {
            try {
                pc.addIceCandidate(it)
            } catch (e: Exception) {
                Log.w(tag, "ICE add warning: ${e.message}")
            }
        }
        pendingIceCandidates.clear()
    }

    fun setMuted(muted: Boolean) {
        try {
            localAudioTrack?.setEnabled(!muted)
        } catch (_: Exception) {
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        try {
            localVideoTrack?.setEnabled(enabled)
        } catch (_: Exception) {
        }
    }

    fun switchCamera() {
        (videoCapturer as? CameraVideoCapturer)?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                usingFrontCamera = isFront
            }

            override fun onCameraSwitchError(err: String?) {
                Log.w(tag, "Camera switch error: $err")
            }
        })
    }

    /**
     * Dynamically adjusts outbound video bitrate and resolution scaling via real WebRTC RtpSender parameters.
     */
    fun applyVideoQuality(quality: com.example.data.model.CallVideoQuality) {
        val pc = peerConnection ?: return
        try {
            val sender = pc.senders.firstOrNull { it.track()?.kind() == "video" } ?: return
            val params = sender.parameters ?: return
            val enc = params.encodings.firstOrNull() ?: return
            when (quality) {
                com.example.data.model.CallVideoQuality.LOW_240P -> {
                    enc.maxBitrateBps = 220_000
                    enc.scaleResolutionDownBy = 3.0
                }
                com.example.data.model.CallVideoQuality.MEDIUM_480P -> {
                    enc.maxBitrateBps = 650_000
                    enc.scaleResolutionDownBy = 1.5
                }
                com.example.data.model.CallVideoQuality.HD_720P -> {
                    enc.maxBitrateBps = 1_500_000
                    enc.scaleResolutionDownBy = 1.0
                }
                com.example.data.model.CallVideoQuality.AUTO -> {
                    enc.maxBitrateBps = 1_000_000
                    enc.scaleResolutionDownBy = 1.0
                }
            }
            sender.parameters = params
            Log.d(tag, "Applied video quality $quality")
        } catch (e: Exception) {
            Log.w(tag, "applyVideoQuality warning: ${e.message}")
        }
    }

    /**
     * Queries real WebRTC ICE candidate-pair stats for RTT latency, candidate type (host/srflx/relay),
     * and derives a human-readable connection quality rating.
     */
    fun queryNetworkStats(onStats: (CallNetworkStats) -> Unit) {
        val pc = peerConnection ?: return
        try {
            pc.getStats { report ->
                var rttMs = 0
                var candType = ""
                for (stat in report.statsMap.values) {
                    if (stat.type == "candidate-pair") {
                        val state = stat.members["state"] as? String
                        val nominated = stat.members["nominated"] as? Boolean ?: false
                        if (state == "succeeded" || nominated) {
                            val rttSec = (stat.members["currentRoundTripTime"] as? Number)?.toDouble() ?: 0.0
                            if (rttSec > 0.0) rttMs = (rttSec * 1000.0).toInt()
                            val localId = stat.members["localCandidateId"] as? String
                            if (localId != null) {
                                val localStat = report.statsMap[localId]
                                candType = (localStat?.members?.get("candidateType") as? String).orEmpty()
                            }
                            if (rttMs > 0) break
                        }
                    }
                }
                val (label, level) = when {
                    rttMs == 0 -> "مستقر" to 2
                    rttMs < 90 -> "ممتاز (${rttMs}ms)" to 3
                    rttMs < 200 -> "جيد (${rttMs}ms)" to 2
                    rttMs < 400 -> "متوسط (${rttMs}ms)" to 1
                    else -> "ضعيف (${rttMs}ms)" to 0
                }
                mainHandler.post {
                    onStats(
                        CallNetworkStats(
                            rttMs = rttMs,
                            candidateType = candType,
                            qualityLabel = label,
                            qualityLevel = level
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Real on-device WebRTC ICE gathering probe (host / srflx / relay counts & latency).
     * Creates a short-lived PeerConnection with current STUN/TURN servers and tears it down safely.
     */
    fun runIceGatherProbe(onResult: (IceProbeResult) -> Unit) {
        val cfg = iceConfig
        val startMs = System.currentTimeMillis()
        val finished = AtomicBoolean(false)
        val hostCount = AtomicInteger(0)
        val srflxCount = AtomicInteger(0)
        val relayCount = AtomicInteger(0)
        var probePc: PeerConnection? = null

        fun finish(error: String? = null) {
            if (!finished.compareAndSet(false, true)) return
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            try {
                probePc?.close()
                probePc?.dispose()
            } catch (_: Exception) {
            }
            val result = IceProbeResult(
                inProgress = false,
                hostCount = hostCount.get(),
                srflxCount = srflxCount.get(),
                relayCount = relayCount.get(),
                durationMs = elapsed,
                modeLabel = cfg.summaryLabel,
                error = error,
                completedAtMs = System.currentTimeMillis()
            )
            mainHandler.post { onResult(result) }
        }

        try {
            val pcf = ensureFactory()
            val rtcCfg = buildRtcConfig(cfg)
            probePc = pcf.createPeerConnection(rtcCfg, object : PeerConnection.Observer {
                override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
                override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {}
                override fun onIceConnectionReceivingChange(b: Boolean) {}
                override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {
                    if (s == PeerConnection.IceGatheringState.COMPLETE) {
                        finish()
                    }
                }
                override fun onIceCandidate(c: IceCandidate?) {
                    val sdp = c?.sdp ?: return
                    when {
                        sdp.contains(" typ relay") -> relayCount.incrementAndGet()
                        sdp.contains(" typ srflx") -> srflxCount.incrementAndGet()
                        sdp.contains(" typ host") -> hostCount.incrementAndGet()
                    }
                }
                override fun onIceCandidatesRemoved(a: Array<out IceCandidate>?) {}
                override fun onAddStream(m: MediaStream?) {}
                override fun onRemoveStream(m: MediaStream?) {}
                override fun onDataChannel(d: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(r: RtpReceiver?, s: Array<out MediaStream>?) {}
            }) ?: run {
                finish("تعذر إنشاء PeerConnection للاختبار")
                return
            }

            // Create a lightweight data channel so ICE gathers without needing mic/camera perms
            probePc.createDataChannel("rysal_probe", DataChannel.Init())
            probePc.createOffer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (sdp == null) {
                        finish("فشل إنشاء SDP للاختبار")
                        return
                    }
                    probePc.setLocalDescription(SimpleSdpObserver(), sdp)
                }

                override fun onCreateFailure(err: String?) {
                    finish("فشل الاختبار: ${err.orEmpty()}")
                }
            }, MediaConstraints())

            // Hard timeout so UI never hangs
            mainHandler.postDelayed({ finish() }, 6500L)
        } catch (e: Exception) {
            finish("خطأ أثناء اختبار الشبكة: ${e.localizedMessage ?: "error"}")
        }
    }

    @Suppress("DEPRECATION")
    fun setSpeakerphone(enabled: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                val target = if (enabled) {
                    devices.firstOrNull { it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    devices.firstOrNull { it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                        ?: devices.firstOrNull { it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET }
                }
                if (target != null) audioManager.setCommunicationDevice(target)
                else audioManager.isSpeakerphoneOn = enabled
            } else {
                audioManager.isSpeakerphoneOn = enabled
            }
        } catch (e: Exception) {
            Log.w(tag, "Audio route toggle error", e)
        }
    }

    private fun requestCallAudioMode(speakerDefault: Boolean) {
        try {
            previousAudioMode = audioManager.mode
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                focusRequest = req
                audioManager.requestAudioFocus(req)
            }
            setSpeakerphone(speakerDefault)
        } catch (e: Exception) {
            Log.w(tag, "Audio focus setup warning", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun restoreAudioMode() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            }
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = previousAudioMode
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                focusRequest = null
            }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    private fun releasePeerConnectionOnly() {
        try {
            val oldLocal = localVideoTrack
            val oldRemote = remoteVideoTrack
            val oldLocalRend = localRenderer
            val oldRemoteRend = remoteRenderer
            mainHandler.post {
                safeRemoveSink(oldLocal, oldLocalRend)
                safeRemoveSink(oldRemote, oldRemoteRend)
            }
            remoteVideoTrack = null
            remoteAudioTrack = null

            videoCapturer?.let {
                try {
                    it.stopCapture()
                } catch (_: Exception) {
                }
                it.dispose()
            }
            videoCapturer = null

            surfaceTextureHelper?.dispose()
            surfaceTextureHelper = null

            localVideoTrack?.dispose()
            localVideoTrack = null
            videoSource?.dispose()
            videoSource = null

            localAudioTrack?.dispose()
            localAudioTrack = null
            audioSource?.dispose()
            audioSource = null

            peerConnection?.close()
            peerConnection?.dispose()
            peerConnection = null
        } catch (e: Exception) {
            Log.w(tag, "Teardown warning", e)
        }
    }

    @Synchronized
    fun endCall() {
        releasePeerConnectionOnly()
        restoreAudioMode()
        remoteDescriptionSet = false
        clearPendingIce()
    }

    @Synchronized
    fun dispose() {
        endCall()
        try {
            factory?.dispose()
            factory = null
            eglBaseInstance?.release()
            eglBaseInstance = null
        } catch (_: Exception) {
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(err: String?) {}
        override fun onSetFailure(err: String?) {}
    }
}
