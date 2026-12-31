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
    val inlineBase64: String?
)

/**
 * Enhanced voice note recorder/player for RYSAL Phase 2:
 *  - Playback speeds from 0.5x up to 3.0x
 *  - VOICE_COMMUNICATION source automatically activates device DSP noise suppression & AGC
 *  - Higher clarity 32kHz / 40kbps AAC capture while keeping inline docs safely under Firestore limits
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

    companion object {
        val SPEED_STEPS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)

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
            // VOICE_COMMUNICATION engages hardware noise suppression, echo cancellation & AGC on most Android devices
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
            // Fallback to plain MIC if VOICE_COMMUNICATION is unavailable on some devices
            try {
                val out = File(voiceDir, "rec_${System.currentTimeMillis()}.m4a")
                currentFile = out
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

    fun stopRecording(): RecordedVoiceNote? {
        val file = currentFile ?: return null
        val durationSec = ((System.currentTimeMillis() - startTimeMs) / 1000L).coerceAtLeast(1L)
        return try {
            recorder?.stop()
            recorder?.release()
            recorder = null
            if (!file.exists() || file.length() == 0L) return null
            val bytes = file.readBytes()
            val b64 = if (bytes.size <= 340_000) Base64.encodeToString(bytes, Base64.NO_WRAP) else null
            val wave = if (samples.isEmpty()) List(20) { 25 } else samples.toList()
            RecordedVoiceNote(file = file, durationSec = durationSec, waveform = wave, inlineBase64 = b64)
        } catch (_: Exception) {
            cancelRecording()
            null
        } finally {
            currentFile = null
        }
    }

    fun cancelRecording() {
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        currentFile?.delete()
        currentFile = null
        samples.clear()
    }

    fun togglePlay(messageId: String, inlineBase64: String?, localFile: File? = null) {
        if (_playingMessageId.value == messageId) {
            stopPlayback()
            return
        }
        stopPlayback()
        val safeId = sanitizeCacheId(messageId)
        val file = localFile?.takeIf { it.exists() } ?: run {
            val baseDir = voiceDir.canonicalFile
            val cached = File(baseDir, "$safeId.m4a").canonicalFile
            if (cached.parentFile != baseDir) return
            if (cached.exists() && cached.length() > 0L) cached
            else if (!inlineBase64.isNullOrBlank()) {
                try {
                    val bytes = Base64.decode(inlineBase64, Base64.DEFAULT)
                    cached.writeBytes(bytes)
                    cached
                } catch (_: Exception) {
                    return
                }
            } else return
        }
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    playbackParams = PlaybackParams().setSpeed(_playbackSpeed.value)
                }
                setOnCompletionListener { stopPlayback() }
                setOnErrorListener { _, _, _ -> stopPlayback(); true }
                start()
            }
            player = mp
            _playingMessageId.value = messageId
        } catch (_: Exception) {
            stopPlayback()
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
    }
}
