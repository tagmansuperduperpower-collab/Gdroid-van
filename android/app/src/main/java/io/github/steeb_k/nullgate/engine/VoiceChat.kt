package io.github.steeb_k.nullgate.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Rebuilt voice room for the current authenticated GVAN network.
 *
 * The previous implementation started audio directly on the Compose thread,
 * published "active" only after construction, never surfaced failures, and kept
 * sending frames when the device had no network. That made the toggle look
 * broken (nothing happened on tap, or it stayed on while producing silence and
 * a stream of send errors). This version:
 *
 *  * checks that the device is online and a peer is connected before starting;
 *  * sets up and tears down audio on a worker coroutine, never the UI thread;
 *  * reports one clear error instead of failing silently or retrying forever;
 *  * has an explicit starting state, a mute switch and speaker/earpiece choice;
 *  * sends 20 ms mono PCM frames over the already-admitted mesh, so no new
 *    socket, port or permission is involved beyond the microphone.
 */
object VoiceChat {
    const val SAMPLE_RATE = 16_000
    private const val FRAME_SAMPLES = 320
    private const val FRAME_BYTES = FRAME_SAMPLES * 2
    private const val QUEUE_FRAMES = 6

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioLock = Mutex()

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()
    private val _starting = MutableStateFlow(false)
    val starting: StateFlow<Boolean> = _starting.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted.asStateFlow()
    private val _route = MutableStateFlow("speaker")
    val route: StateFlow<String> = _route.asStateFlow()
    private val _localSpeaking = MutableStateFlow(false)
    val localSpeaking: StateFlow<Boolean> = _localSpeaking.asStateFlow()
    private val _voiceLevel = MutableStateFlow(0)
    val voiceLevel: StateFlow<Int> = _voiceLevel.asStateFlow()
    private val _speakingPeers = MutableStateFlow<Set<String>>(emptySet())
    val speakingPeers: StateFlow<Set<String>> = _speakingPeers.asStateFlow()

    @Volatile private var session = 0
    private var startJob: Job? = null
    private var releaseJob: Job? = null
    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var speakingCleanupJob: Job? = null

    private var audioContext: Context? = null
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var player: AudioTrack? = null
    private var playbackQueue: ArrayBlockingQueue<ByteArray>? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var automaticGainControl: AutomaticGainControl? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private val peerActivity = ConcurrentHashMap<String, Long>()

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun reportPermissionDenied() {
        _error.value = "Microphone permission is required for voice chat."
    }

    fun clearError() {
        _error.value = null
    }

    /**
     * Start asynchronously. Safe to call from the UI thread: all blocking audio
     * setup happens on [scope]. Refuses to start on a device that is offline or
     * has no connected member, because the old version started a microphone and
     * playback session that had nowhere to send or receive audio.
     */
    fun startAsync(context: Context) {
        if (_active.value || _starting.value) return
        val app = context.applicationContext
        val status = EngineHolder.status.value
        if (status?.online != true) {
            _error.value = "Join a network and go online first."
            return
        }
        if (status.members.none { it.online && !it.isSelf }) {
            _error.value = "Wait for another member to come online."
            return
        }
        if (!hasPermission(app)) {
            reportPermissionDenied()
            return
        }
        _error.value = null
        _starting.value = true
        val token = ++session
        startJob = scope.launch {
            try {
                // A stop that is still releasing the previous session must finish
                // before this start touches shared audio fields.
                releaseJob?.join()
                audioLock.withLock { startAudio(app, token) }
            } catch (t: Throwable) {
                if (token == session) {
                    _active.value = false
                    _error.value = friendly(t)
                    audioLock.withLock { releaseAudioLocked() }
                }
            } finally {
                if (token == session) _starting.value = false
            }
        }
    }

    /** Stop immediately from the UI's point of view; resources are freed off-thread. */
    @Synchronized
    fun stop() {
        session++
        startJob?.cancel()
        startJob = null
        _active.value = false
        _starting.value = false
        _muted.value = false
        _error.value = null
        releaseJob = scope.launch { audioLock.withLock { releaseAudioLocked() } }
    }

    fun setMuted(muted: Boolean) {
        _muted.value = muted
    }

    /** Android 9-compatible route control; API 31 communication devices are optional. */
    fun setSpeakerOutput(context: Context, speaker: Boolean) {
        _route.value = if (speaker) "speaker" else "earpiece"
        runCatching {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audio.isSpeakerphoneOn = speaker
        }
    }

    /** Called by the authenticated Rust event bridge for a remote member frame. */
    fun receiveFromPeer(peerId: String, payload: ByteArray) {
        if (!_active.value || payload.size != FRAME_BYTES) return
        val queue = playbackQueue ?: return
        if (queue.size >= QUEUE_FRAMES) queue.poll()
        queue.offer(amplify(payload, 1.25f))
        if (averageLevel(payload) > 280) markPeerSpeaking(peerId)
    }

    private fun startAudio(context: Context, token: Int) {
        if (token != session) return
        audioContext = context
        val minRecord = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val minPlay = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minRecord <= 0 || minPlay <= 0) {
            throw IllegalStateException("This device's audio system does not support 16 kHz voice.")
        }

        val track = buildTrack(minPlay)
        val record = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minRecord, FRAME_BYTES * 3))
                .build()
                .also {
                    if (it.state != AudioRecord.STATE_INITIALIZED) {
                        it.release()
                        throw IllegalStateException("The microphone could not be opened.")
                    }
                }
        } catch (t: Throwable) {
            track.release()
            throw t
        }

        try {
            // Playback first: if the speaker path fails, no microphone is left open.
            track.play()
            check(track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                "The speaker could not start."
            }
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                "The microphone could not start recording."
            }
        } catch (t: Throwable) {
            runCatching { record.release() }
            runCatching { track.release() }
            throw t
        }

        if (token != session) {
            runCatching { record.stop() }
            runCatching { record.release() }
            runCatching { track.stop() }
            runCatching { track.release() }
            return
        }

        recorder = record
        player = track
        playbackQueue = ArrayBlockingQueue(QUEUE_FRAMES)
        echoCanceler = runCatching {
            AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
        }.getOrNull()
        automaticGainControl = runCatching {
            AutomaticGainControl.create(record.audioSessionId)?.apply { enabled = true }
        }.getOrNull()
        noiseSuppressor = runCatching {
            NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
        }.getOrNull()
        _localSpeaking.value = false
        // Put the device in communication mode and honour the chosen route before
        // the first frame. Without this the track can open on the earpiece at a
        // very low volume, which reads as "voice started but I can't hear anyone".
        runCatching {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audio.isSpeakerphoneOn = _route.value == "speaker"
        }
        _active.value = true
        runCatching { NullgateVpnService.promoteForVoice(context) }

        playbackJob = scope.launch {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            while (isActive && _active.value) {
                val next = playbackQueue?.poll()
                if (next == null) {
                    delay(4)
                    continue
                }
                val written = runCatching {
                    track.write(next, 0, next.size, AudioTrack.WRITE_BLOCKING)
                }.getOrElse { t ->
                    fail("Voice playback stopped: ${t.message ?: "audio error"}")
                    return@launch
                }
                if (written < 0) {
                    fail("Voice playback stopped (code $written).")
                    return@launch
                }
            }
        }
        captureJob = scope.launch {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val frame = ByteArray(FRAME_BYTES)
            while (isActive && _active.value) {
                val filled = readFrame(record, frame)
                if (filled < 0) {
                    fail("The microphone stopped working.")
                    return@launch
                }
                if (filled == 0) {
                    delay(2)
                    continue
                }
                val level = averageLevel(frame)
                _localSpeaking.value = level > 380
                _voiceLevel.value = level
                if (!_muted.value) {
                    EngineHolder.broadcastVoice(applyGain(frame, 1.0f))
                }
            }
        }
    }

    private fun buildTrack(minPlay: Int): AudioTrack {
        val lowLatency = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minPlay, FRAME_BYTES * 4))
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .takeIf { it.state == AudioTrack.STATE_INITIALIZED }
        }.getOrNull()
        if (lowLatency != null) return lowLatency
        // Some Android 9/10 vendor audio HALs reject LOW_LATENCY even though
        // normal streaming playback is supported.
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minPlay, FRAME_BYTES * 6))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .also {
                if (it.state != AudioTrack.STATE_INITIALIZED) {
                    it.release()
                    throw IllegalStateException("The speaker could not be opened.")
                }
            }
    }

    /** Read one complete 20 ms frame; returns -1 on a fatal error, 0 on timeout. */
    private fun readFrame(record: AudioRecord, frame: ByteArray): Int {
        var filled = 0
        while (filled < frame.size && _active.value) {
            val n = record.read(frame, filled, frame.size - filled)
            if (n < 0) return -1
            if (n == 0) return 0
            filled += n
        }
        return if (filled == frame.size) filled else 0
    }

    private fun fail(message: String) {
        if (_active.value) _error.value = message
        _active.value = false
        _localSpeaking.value = false
        releaseJob = scope.launch { audioLock.withLock { releaseAudioLocked() } }
    }

    /** Must be called with [audioLock] held (or from start setup failure). */
    private fun releaseAudioLocked() {
        _active.value = false
        captureJob?.cancel()
        captureJob = null
        playbackJob?.cancel()
        playbackJob = null
        speakingCleanupJob?.cancel()
        speakingCleanupJob = null
        peerActivity.clear()
        _speakingPeers.value = emptySet()
        _localSpeaking.value = false
        recorder?.let { rec ->
            runCatching { if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop() }
            runCatching { rec.release() }
        }
        player?.let { track ->
            runCatching { if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop() }
            runCatching { track.release() }
        }
        playbackQueue?.clear()
        playbackQueue = null
        runCatching { echoCanceler?.release() }
        runCatching { automaticGainControl?.release() }
        runCatching { noiseSuppressor?.release() }
        recorder = null
        player = null
        echoCanceler = null
        automaticGainControl = null
        noiseSuppressor = null
        audioContext?.let { ctx ->
            runCatching {
                val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audio.mode = AudioManager.MODE_NORMAL
                @Suppress("DEPRECATION")
                audio.isSpeakerphoneOn = false
            }
        }
        audioContext = null
    }

    private fun markPeerSpeaking(peerId: String) {
        peerActivity[peerId] = System.currentTimeMillis()
        _speakingPeers.value = peerActivity.keys.toSet()
        if (speakingCleanupJob?.isActive != true) {
            speakingCleanupJob = scope.launch {
                while (_active.value && peerActivity.isNotEmpty()) {
                    delay(100)
                    val cutoff = System.currentTimeMillis() - 450
                    peerActivity.entries.removeIf { it.value < cutoff }
                    _speakingPeers.value = peerActivity.keys.toSet()
                }
                _speakingPeers.value = emptySet()
            }
        }
    }

    private fun averageLevel(frame: ByteArray): Int {
        var total = 0L
        var i = 0
        while (i + 1 < frame.size) {
            val sample = (frame[i].toInt() and 0xff) or (frame[i + 1].toInt() shl 8)
            total += abs(sample.toShort().toInt())
            i += 2
        }
        return (total / (frame.size / 2)).toInt()
    }

    private fun amplify(frame: ByteArray, gain: Float): ByteArray = applyGain(frame, gain)

    private fun applyGain(frame: ByteArray, gain: Float): ByteArray {
        if (gain == 1.0f) return frame.copyOf()
        val adjusted = ByteArray(frame.size)
        var i = 0
        while (i + 1 < frame.size) {
            val sample = (frame[i].toInt() and 0xff) or (frame[i + 1].toInt() shl 8)
            val boosted = (sample.toShort().toInt() * gain).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            adjusted[i] = boosted.toByte()
            adjusted[i + 1] = (boosted shr 8).toByte()
            i += 2
        }
        return adjusted
    }

    private fun friendly(t: Throwable): String = when {
        t is SecurityException -> "Microphone permission is required for voice chat."
        !t.message.isNullOrBlank() -> t.message!!
        else -> "Voice chat could not start."
    }
}
