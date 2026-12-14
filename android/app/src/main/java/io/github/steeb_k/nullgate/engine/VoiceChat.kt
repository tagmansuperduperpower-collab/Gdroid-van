package io.github.steeb_k.nullgate.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioFormat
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ArrayBlockingQueue
import kotlin.math.abs

/**
 * Development voice room for the current authenticated GVAN network.
 *
 * Audio is deliberately small, mono PCM frames for the first transport slice:
 * 16 kHz / 16-bit / 20 ms (640 bytes). Frames are sent by EngineHolder over the
 * already PSK-admitted mesh datagram, never through a public microphone socket.
 */
object VoiceChat {
    const val SAMPLE_RATE = 16_000
    private const val FRAME_SAMPLES = 320
    private const val FRAME_BYTES = FRAME_SAMPLES * 2

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()
    private val _localSpeaking = MutableStateFlow(false)
    val localSpeaking: StateFlow<Boolean> = _localSpeaking.asStateFlow()
    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing.asStateFlow()
    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()
    private val _speakingPeers = MutableStateFlow<Set<String>>(emptySet())
    val speakingPeers: StateFlow<Set<String>> = _speakingPeers.asStateFlow()
    data class AudioDiagnostics(
        val inputLevel: Int = 0,
        val queuedFrames: Int = 0,
        val droppedFrames: Long = 0,
        val route: String = "default",
        val estimatedLatencyMs: Int = 80,
    )
    private val _diagnostics = MutableStateFlow(AudioDiagnostics())
    val diagnostics: StateFlow<AudioDiagnostics> = _diagnostics.asStateFlow()
    private val _inputGain = MutableStateFlow(1.0f)
    val inputGain: StateFlow<Float> = _inputGain.asStateFlow()
    private val _outputGain = MutableStateFlow(1.35f)
    val outputGain: StateFlow<Float> = _outputGain.asStateFlow()
    @Volatile private var droppedFrames = 0L
    @Volatile private var outputSpeaker = false
    @Volatile private var targetQueueFrames = 3
    @Volatile private var intentionalStop = false
    private var lastContext: Context? = null
    private var reconnectJob: Job? = null
    private val peerActivity = ConcurrentHashMap<String, Long>()
    private var speakingCleanupJob: Job? = null

    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var player: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var automaticGainControl: AutomaticGainControl? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var playbackQueue: ArrayBlockingQueue<ByteArray>? = null

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun setInputGain(value: Float) { _inputGain.value = value.coerceIn(.6f, 2.0f) }

    fun setOutputGain(value: Float) { _outputGain.value = value.coerceIn(.6f, 2.0f) }

    /** Android 9-compatible route control; API 31 communication devices are optional. */
    fun setSpeakerOutput(context: Context, speaker: Boolean) {
        outputSpeaker = speaker
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        @Suppress("DEPRECATION")
        audio.isSpeakerphoneOn = speaker
        _diagnostics.value = _diagnostics.value.copy(route = if (speaker) "speaker" else "earpiece")
    }

    @Synchronized
    fun start(context: Context): Boolean {
        if (_active.value) return true
        if (!hasPermission(context)) return false
        lastContext = context.applicationContext
        intentionalStop = false
        reconnectJob?.cancel()
        reconnectJob = null
        _lastError.value = null
        droppedFrames = 0L
        targetQueueFrames = 3
        _diagnostics.value = _diagnostics.value.copy(droppedFrames = 0, queuedFrames = 0)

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
        if (minRecord <= 0 || minPlay <= 0) return false

        // Keep only a few frames queued: this limits end-to-end voice latency while
        // still giving the audio thread enough room for normal scheduler jitter.
        val record: AudioRecord = runCatching {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minRecord, FRAME_BYTES * 2))
                .build()
        }.getOrNull() ?: return false
        val track: AudioTrack = runCatching {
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
        }.getOrNull() ?: runCatching {
            // Some Android 9/10 vendor audio HALs reject LOW_LATENCY even though
            // normal streaming playback is supported.  Falling back keeps voice
            // usable on armeabi-v7a and older devices instead of failing start().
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
                .setBufferSizeInBytes(maxOf(minPlay, FRAME_BYTES * 6))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: run {
            record.release()
            return false
        }

        recorder = record
        player = track
        // A six-frame hard cap gives the adaptive target room to grow under
        // scheduler jitter without allowing unbounded latency.
        playbackQueue = ArrayBlockingQueue(6)
        // These are platform-provided voice effects. They process this app's mic
        // path only; they do not capture or unlock audio from other applications.
        echoCanceler = runCatching { AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true } }.getOrNull()
        automaticGainControl = runCatching { AutomaticGainControl.create(record.audioSessionId)?.apply { enabled = true } }.getOrNull()
        noiseSuppressor = runCatching { NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true } }.getOrNull()
        // Start both endpoints before publishing active=true.  Android 9/10 HALs
        // can reject either operation after construction; publishing first left
        // the UI stuck ON while both worker coroutines had already died.
        try {
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                "microphone did not enter recording state"
            }
            track.play()
            check(track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                "speaker did not enter playback state"
            }
        } catch (t: Throwable) {
            fail("Voice chat could not start", t)
            return false
        }
        _active.value = true
        NullgateVpnService.promoteForVoice(context.applicationContext)
        playbackJob = scope.launch {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            while (isActive && _active.value) {
                val next = playbackQueue?.poll()
                if (next == null) {
                    delay(4)
                } else {
                    // A dedicated audio worker avoids blocking the Rust callback
                    // thread and avoids WRITE_NON_BLOCKING silently dropping quiet
                    // frames when Android's output buffer is briefly full.
                    val written = runCatching {
                        track.write(next, 0, next.size, AudioTrack.WRITE_BLOCKING)
                    }.getOrElse {
                        fail("Voice playback stopped", it)
                        return@launch
                    }
                    if (written < 0) {
                        fail("Voice playback stopped (code $written)", null)
                        return@launch
                    }
                }
            }
        }
        captureJob = scope.launch {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val frame = ByteArray(FRAME_BYTES)
            try {
                while (isActive && _active.value) {
                    var filled = 0
                    while (filled < frame.size && isActive && _active.value) {
                        val n = record.read(frame, filled, frame.size - filled)
                        if (n < 0) {
                            fail("Microphone read failed (code $n)", null)
                            return@launch
                        }
                        if (n == 0) {
                            delay(2)
                            continue
                        }
                        filled += n
                    }
                    if (filled == frame.size) {
                        val level = averageLevel(frame)
                        _localSpeaking.value = level > 420
                        _diagnostics.value = _diagnostics.value.copy(inputLevel = level, route = if (outputSpeaker) "speaker" else "earpiece")
                        EngineHolder.broadcastVoice(applyInputGain(frame))
                    }
                }
            } finally {
                _localSpeaking.value = false
                runCatching { record.stop() }
            }
        }
        return true
    }

    @Synchronized
    fun stop() {
        intentionalStop = true
        reconnectJob?.cancel()
        reconnectJob = null
        cleanup()
    }

    @Synchronized
    private fun cleanup() {
        _active.value = false
        captureJob?.cancel()
        captureJob = null
        playbackJob?.cancel()
        playbackJob = null
        speakingCleanupJob?.cancel()
        speakingCleanupJob = null
        peerActivity.clear()
        _speakingPeers.value = emptySet()
        recorder?.let { runCatching { it.release() } }
        player?.let { runCatching { it.release() } }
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
        _localSpeaking.value = false
        _diagnostics.value = AudioDiagnostics()
    }

    private fun fail(message: String, cause: Throwable?) {
        val shouldReconnect = !intentionalStop && lastContext != null
        _lastError.value = cause?.message?.let { "$message: $it" } ?: message
        cleanup()
        if (shouldReconnect) scheduleReconnect()
    }

    private fun scheduleReconnect() {
        if (reconnectJob?.isActive == true || intentionalStop) return
        val context = lastContext ?: return
        reconnectJob = scope.launch {
            var attempt = 0
            while (isActive && !intentionalStop && !_active.value && attempt < 5) {
                delay((250L shl attempt).coerceAtMost(4_000L))
                if (intentionalStop || _active.value) break
                reconnectJob = null
                if (start(context)) return@launch
                attempt += 1
            }
            if (!_active.value && !intentionalStop) {
                _lastError.value = "Voice reconnect failed after ${attempt.coerceAtLeast(1)} attempts"
            }
        }
    }

    /** Called by the authenticated Rust event bridge for a remote member frame. */
    fun receive(payload: ByteArray) {
        if (!_active.value || payload.size != FRAME_BYTES) return
        player?.let { track ->
            // Add a modest digital gain at the receiver, with hard limiting to
            // prevent PCM clipping. This makes quiet peers easier to hear without
            // inflating packet size or introducing a buffering delay.
            val audible = amplifyForPlayback(payload)
            // Keep a small adaptive target inside a six-frame hard cap. Under
            // bursty scheduler/relay jitter the target grows; when stable it
            // shrinks again to recover low latency.
            playbackQueue?.let { queue ->
                if (queue.size >= targetQueueFrames) {
                    queue.poll()
                    droppedFrames += 1
                    targetQueueFrames = (targetQueueFrames + 1).coerceAtMost(6)
                } else if (queue.size <= 1 && droppedFrames == 0L) {
                    targetQueueFrames = (targetQueueFrames - 1).coerceAtLeast(2)
                }
                queue.offer(audible)
                _diagnostics.value = _diagnostics.value.copy(
                    queuedFrames = queue.size,
                    droppedFrames = droppedFrames,
                    estimatedLatencyMs = queue.size * 20 + 20,
                )
            }
        }
    }

    /** Mark a remote member as speaking until their next quiet window. */
    fun receiveFromPeer(peerId: String, payload: ByteArray) {
        if (!_active.value || payload.size != FRAME_BYTES) return
        // Play every frame. Gating playback on a loudness threshold dropped quiet
        // speech mid-sentence (the "voice cuts out / sounds broken" reports); the
        // level is only a hint for the "who is speaking" indicator.
        val speaking = averageLevel(payload) > 260
        if (speaking) {
            val now = System.currentTimeMillis()
            peerActivity[peerId] = now
            _speakingPeers.value = peerActivity.keys.toSet()
            if (speakingCleanupJob?.isActive != true) {
                speakingCleanupJob = scope.launch {
                    while (_active.value && peerActivity.isNotEmpty()) {
                        delay(100)
                        val cutoff = System.currentTimeMillis() - 420
                        peerActivity.entries.removeIf { it.value < cutoff }
                        _speakingPeers.value = peerActivity.keys.toSet()
                    }
                    _speakingPeers.value = emptySet()
                }
            }
        }
        receive(payload)
    }

    /** Four-second local loopback test; it never broadcasts audio to the network. */
    fun testLocal(context: Context) {
        if (_testing.value || !hasPermission(context)) return
        _testing.value = true
        scope.launch {
            val minRecord = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val minPlay = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val record = runCatching {
                AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minRecord, FRAME_BYTES * 4))
            }.getOrNull()
            val track = runCatching {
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
                    .setBufferSizeInBytes(maxOf(minPlay, FRAME_BYTES * 8))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()
            if (record == null || track == null) {
                record?.release(); track?.release(); _testing.value = false; return@launch
            }
            val frame = ByteArray(FRAME_BYTES)
            runCatching {
                record.startRecording(); track.play()
                val until = System.currentTimeMillis() + 4_000
                while (System.currentTimeMillis() < until) {
                    val n = record.read(frame, 0, frame.size)
                    if (n == frame.size) track.write(frame, 0, n, AudioTrack.WRITE_BLOCKING)
                }
            }
            runCatching { record.stop() }; runCatching { track.stop() }
            record.release(); track.release(); _testing.value = false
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

    private fun amplifyForPlayback(frame: ByteArray): ByteArray {
        val amplified = ByteArray(frame.size)
        var i = 0
        while (i + 1 < frame.size) {
            val sample = (frame[i].toInt() and 0xff) or (frame[i + 1].toInt() shl 8)
            val boosted = (sample.toShort().toInt() * _outputGain.value).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            amplified[i] = boosted.toByte()
            amplified[i + 1] = (boosted shr 8).toByte()
            i += 2
        }
        return amplified
    }

    private fun applyInputGain(frame: ByteArray): ByteArray {
        val gain = _inputGain.value
        if (gain == 1.0f) return frame.copyOf()
        val adjusted = ByteArray(frame.size)
        var i = 0
        while (i + 1 < frame.size) {
            val sample = (frame[i].toInt() and 0xff) or (frame[i + 1].toInt() shl 8)
            val boosted = (sample.toShort().toInt() * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            adjusted[i] = boosted.toByte()
            adjusted[i + 1] = (boosted shr 8).toByte()
            i += 2
        }
        return adjusted
    }
}
