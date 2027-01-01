package com.example.data.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class RecordedVoiceNote(
    val file: File,
    val durationSec: Long,
    val waveform: List<Int>,
    val inlineBase64: String?,
    val sizeBytes: Int = 0,
    val exceedsInlineLimit: Boolean = false
)

enum class VoiceStopError {
    TOO_SHORT,
    EMPTY_OR_CORRUPT,
    RECORDER_FAILURE
}

sealed interface VoiceStopResult {
    data class Success(val note: RecordedVoiceNote) : VoiceStopResult
    data class Failure(val reason: VoiceStopError) : VoiceStopResult
}

/**
 * Hardened Phase 3 voice note recorder/player:
 *  - Single active playback enforced globally
 *  - Live playback position/duration & seekTo support
 *  - Minimum duration & empty/corrupt recording guards
 *  - Explicit inline-size flag when audio exceeds Firestore's safe Base64 limit
 *  - Guaranteed release of MediaRecorder / MediaPlayer on stop, error, or lifecycle leave
 */
class VoiceNoteManager(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var currentFile: File? = null
    private var startTimeMs: Long = 0L
    private val samples = mutableListOf<Int>()

    private val _playingMessageId = MutableStateFlow<String?>(null)
    val playingMessageId = _playingMessageId.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed = _playbackSpeed.asStateFlow()

    private val _playbackPositionMs = MutableStateFlow(0)
    val playbackPositionMs = _playbackPositionMs.asStateFlow()

    private val _playbackDurationMs = MutableStateFlow(0)
    val playbackDurationMs = _playbackDurationMs.asStateFlow()

    private val _playbackError = MutableStateFlow<String?>(null)
    val playbackError = _playbackError.asStateFlow()

    companion object {
        val SPEED_STEPS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)
        const val MAX_INLINE_AUDIO_BYTES = 340_000

        internal fun sanitizeCacheId(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120).ifBlank { "voice" }
    }

    private val voiceDir: File
        get() = File(context.cacheDir, "voice_notes").apply { if (!exists()) mkdirs() }

    fun startRecording(noiseSuppression: Boolean = true): Boolean {
        stopPlayback()
        cancelRecording()
        return try {
            val out = File(voiceDir, "rec_${System.currentTimeMillis()}.m4a")
            currentFile = out
            samples.clear()
            startTimeMs = System.currentTimeMillis()
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(
                if (noiseSuppression) MediaRecorder.AudioSource.VOICE_COMMUNICATION
                else MediaRecorder.AudioSource.MIC
            )
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(if (noiseSuppression) 32000 else 16000)
            mr.setAudioEncodingBitRate(if (noiseSuppression) 36000 else 24000)
            mr.setOutputFile(out.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            true
        } catch (_: Exception) {
            try {
                val out = File(voiceDir, "rec_${System.currentTimeMillis()}.m4a")
                currentFile = out
                samples.clear()
                startTimeMs = System.currentTimeMillis()
                val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context)
                else @Suppress("DEPRECATION") MediaRecorder()
                mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mr.setAudioSamplingRate(16000)
                mr.setAudioEncodingBitRate(24000)
                mr.setOutputFile(out.absolutePath)
                mr.prepare()
                mr.start()
                recorder = mr
                true
            } catch (_: Exception) {
                cancelRecording()
                false
            }
        }
    }

    fun sampleAmplitude(): Int {
        val amp = try {
            recorder?.maxAmplitude ?: 0
        } catch (_: Exception) {
            0
        }
        val normalized = (amp / 327).coerceIn(8, 100)
        if (samples.size < 48) samples.add(normalized)
        return normalized
    }

    fun stopRecordingDetailed(): VoiceStopResult {
        val file = currentFile ?: return VoiceStopResult.Failure(VoiceStopError.EMPTY_OR_CORRUPT)
        val elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
        val durationSec = (elapsedMs / 1000L).coerceAtLeast(1L)
        return try {
            recorder?.stop()
            recorder?.release()
            recorder = null
            if (!file.exists() || file.length() == 0L) {
                file.delete()
                return VoiceStopResult.Failure(VoiceStopError.EMPTY_OR_CORRUPT)
            }
            val bytes = file.readBytes()
            if (!MediaValidation.isVoiceRecordingValid(elapsedMs, bytes.size)) {
                file.delete()
                return VoiceStopResult.Failure(
                    if (elapsedMs < MediaValidation.MIN_VOICE_DURATION_MS) VoiceStopError.TOO_SHORT
                    else VoiceStopError.EMPTY_OR_CORRUPT
                )
            }
            val exceeds = bytes.size > MAX_INLINE_AUDIO_BYTES
            val b64 = if (!exceeds) Base64.encodeToString(bytes, Base64.NO_WRAP) else null
            val wave = if (samples.isEmpty()) List(20) { 25 } else samples.toList()
            VoiceStopResult.Success(
                RecordedVoiceNote(
                    file = file,
                    durationSec = durationSec,
                    waveform = wave,
                    inlineBase64 = b64,
                    sizeBytes = bytes.size,
                    exceedsInlineLimit = exceeds
                )
            )
        } catch (_: Exception) {
            cancelRecording()
            VoiceStopResult.Failure(VoiceStopError.RECORDER_FAILURE)
        } finally {
            currentFile = null
        }
    }

    fun stopRecording(): RecordedVoiceNote? =
        (stopRecordingDetailed() as? VoiceStopResult.Success)?.note

    fun cancelRecording() {
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        currentFile?.delete()
        currentFile = null
        samples.clear()
    }

    fun clearPlaybackError() {
        _playbackError.value = null
    }

    fun togglePlay(messageId: String, inlineBase64: String?, localFile: File? = null): Boolean {
        _playbackError.value = null
        if (_playingMessageId.value == messageId) {
            stopPlayback()
            return false
        }
        stopPlayback()
        val safeId = sanitizeCacheId(messageId)
        val file = localFile?.takeIf { it.exists() && it.length() > 0L } ?: run {
            val baseDir = voiceDir.canonicalFile
            val cached = File(baseDir, "$safeId.m4a").canonicalFile
            if (cached.parentFile != baseDir) return false
            if (cached.exists() && cached.length() > 0L) cached
            else if (!inlineBase64.isNullOrBlank()) {
                try {
                    val bytes = Base64.decode(inlineBase64, Base64.DEFAULT)
                    if (bytes.isEmpty()) {
                        _playbackError.value = "empty"
                        return false
                    }
                    cached.writeBytes(bytes)
                    cached
                } catch (_: Exception) {
                    _playbackError.value = "corrupt"
                    return false
                }
            } else {
                _playbackError.value = "missing"
                return false
            }
        }
        return try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    playbackParams = PlaybackParams().setSpeed(_playbackSpeed.value)
                }
                setOnCompletionListener { stopPlayback() }
                setOnErrorListener { _, _, _ ->
                    _playbackError.value = "corrupt"
                    stopPlayback()
                    true
                }
                start()
            }
            player = mp
            _playbackDurationMs.value = mp.duration.coerceAtLeast(0)
            _playbackPositionMs.value = 0
            _playingMessageId.value = messageId
            true
        } catch (_: Exception) {
            _playbackError.value = "corrupt"
            stopPlayback()
            false
        }
    }

    fun updatePlaybackProgress() {
        val mp = player ?: return
        try {
            if (mp.isPlaying) {
                _playbackPositionMs.value = mp.currentPosition.coerceAtLeast(0)
                _playbackDurationMs.value = mp.duration.coerceAtLeast(_playbackDurationMs.value)
            }
        } catch (_: Exception) {
        }
    }

    fun seekTo(positionMs: Int) {
        val mp = player ?: return
        try {
            val clamped = positionMs.coerceIn(0, mp.duration.coerceAtLeast(0))
            mp.seekTo(clamped)
            _playbackPositionMs.value = clamped
        } catch (_: Exception) {
        }
    }

    fun cycleSpeed() {
        val curIdx = SPEED_STEPS.indexOfFirst { it == _playbackSpeed.value }.coerceAtLeast(0)
        val next = SPEED_STEPS[(curIdx + 1) % SPEED_STEPS.size]
        setSpeed(next)
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        _playbackSpeed.value = clamped
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && player?.isPlaying == true) {
                player?.playbackParams = PlaybackParams().setSpeed(clamped)
            }
        } catch (_: Exception) {
        }
    }

    fun stopPlayback() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        _playingMessageId.value = null
        _playbackPositionMs.value = 0
        _playbackDurationMs.value = 0
    }

    fun releaseAll() {
        stopPlayback()
        cancelRecording()
    }
}
