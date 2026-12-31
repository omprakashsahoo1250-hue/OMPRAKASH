package com.example.recording

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Process
import androidx.core.content.ContextCompat
import com.example.data.AudioSourceMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Low-RAM dual PCM audio engine that mixes stereo internal game audio (AudioPlaybackCapture)
 * with mono microphone voice comms simultaneously, preserving left/right footsteps for BGMI.
 */
class DualAudioCaptureEngine(
    private val context: Context,
    private val mediaProjection: MediaProjection?,
    private val mode: AudioSourceMode,
    private val internalGain: Float,
    private val micGain: Float,
    private val lowRamMode: Boolean,
) {
    companion object {
        const val SAMPLE_RATE = 44_100
        const val CHANNEL_COUNT = 2
        const val SAMPLES_PER_FRAME_PAIR = 1024 // ~23.2 ms stereo frame
        const val PCM_FRAME_BYTES = SAMPLES_PER_FRAME_PAIR * CHANNEL_COUNT * 2 // 4096 bytes
    }

    private var internalRecord: AudioRecord? = null
    private var micRecord: AudioRecord? = null

    @Volatile
    private var running = false

    @Volatile
    private var paused = false

    @Volatile
    var micMuted = false

    @Volatile
    var currentPeakLevel: Float = 0f
        private set

    private var workerThread: Thread? = null

    fun hasActiveAudio(): Boolean = internalRecord != null || micRecord != null

    @SuppressLint("MissingPermission")
    fun prepare(): Boolean {
        if (mode == AudioSourceMode.NONE) return false
        val hasMicPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPermission) return false

        val minStereoBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(PCM_FRAME_BYTES * 2)

        val minMonoBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(SAMPLES_PER_FRAME_PAIR * 2 * 2)

        // Smaller multiplier in 6GB RAM Safe Mode for lower memory & tighter sync
        val bufMultiplier = if (lowRamMode) 2 else 3

        val projection = mediaProjection
        if (mode.supportsInternal && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && projection != null) {
            runCatching {
                val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                    .build()
                val rec = AudioRecord.Builder()
                    .setAudioFormat(format)
                    .setAudioPlaybackCaptureConfig(config)
                    .setBufferSizeInBytes(minStereoBuf * bufMultiplier)
                    .build()
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    internalRecord = rec
                } else {
                    rec.release()
                }
            }
        }

        if (mode.supportsMic) {
            runCatching {
                val source = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION
                } else {
                    MediaRecorder.AudioSource.MIC
                }
                val rec = AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minMonoBuf * bufMultiplier,
                )
                val ready = if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    rec
                } else {
                    rec.release()
                    AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minMonoBuf * bufMultiplier,
                    )
                }
                if (ready.state == AudioRecord.STATE_INITIALIZED) {
                    micRecord = ready
                } else {
                    ready.release()
                }
            }
        }

        return internalRecord != null || micRecord != null
    }

    fun start(onPcmChunk: (data: ByteArray, length: Int) -> Unit) {
        if (running || !hasActiveAudio()) return
        running = true
        runCatching { internalRecord?.startRecording() }
        runCatching { micRecord?.startRecording() }

        workerThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            // Single reused buffers — zero allocations inside the loop
            val internalBuf = ShortArray(SAMPLES_PER_FRAME_PAIR * CHANNEL_COUNT)
            val micBuf = ShortArray(SAMPLES_PER_FRAME_PAIR)
            val outBytes = ByteArray(PCM_FRAME_BYTES)

            while (running) {
                val intRec = internalRecord
                val mRec = micRecord

                var intRead = 0
                var micRead = 0

                if (intRec != null) {
                    intRead = intRec.read(internalBuf, 0, internalBuf.size, AudioRecord.READ_BLOCKING)
                    if (intRead < 0) intRead = 0
                }
                if (mRec != null) {
                    micRead = if (intRec != null) {
                        // Keep non-blocking on mic when internal drives timing so capture never stalls
                        mRec.read(micBuf, 0, micBuf.size, AudioRecord.READ_NON_BLOCKING)
                    } else {
                        mRec.read(micBuf, 0, micBuf.size, AudioRecord.READ_BLOCKING)
                    }
                    if (micRead < 0) micRead = 0
                }

                if (paused) {
                    currentPeakLevel = 0f
                    continue
                }

                val pairCount = max(intRead / 2, micRead).coerceAtMost(SAMPLES_PER_FRAME_PAIR)
                if (pairCount <= 0) {
                    runCatching { Thread.sleep(4) }
                    continue
                }

                val effectiveMicGain = if (micMuted) 0f else micGain
                var sumSquares = 0.0
                var byteIdx = 0

                for (i in 0 until pairCount) {
                    val leftIn = if (i * 2 < intRead) internalBuf[i * 2] * internalGain else 0f
                    val rightIn = if (i * 2 + 1 < intRead) internalBuf[i * 2 + 1] * internalGain else 0f
                    val micSample = if (i < micRead && effectiveMicGain > 0f) micBuf[i] * effectiveMicGain else 0f

                    val mixedL = softLimitToShort(leftIn + micSample)
                    val mixedR = softLimitToShort(rightIn + micSample)

                    outBytes[byteIdx++] = (mixedL.toInt() and 0xFF).toByte()
                    outBytes[byteIdx++] = ((mixedL.toInt() shr 8) and 0xFF).toByte()
                    outBytes[byteIdx++] = (mixedR.toInt() and 0xFF).toByte()
                    outBytes[byteIdx++] = ((mixedR.toInt() shr 8) and 0xFF).toByte()

                    val peak = max(abs(mixedL.toInt()), abs(mixedR.toInt()))
                    sumSquares += (peak * peak).toDouble()
                }

                val rms = sqrt(sumSquares / pairCount) / Short.MAX_VALUE.toDouble()
                currentPeakLevel = (rms * 2.4).toFloat().coerceIn(0f, 1f)

                onPcmChunk(outBytes, byteIdx)
            }
        }, "TurboRec-AudioMixer").apply { start() }
    }

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
    }

    fun stop() {
        running = false
        currentPeakLevel = 0f
        runCatching { workerThread?.join(500) }
        workerThread = null
        runCatching { internalRecord?.stop() }
        runCatching { internalRecord?.release() }
        internalRecord = null
        runCatching { micRecord?.stop() }
        runCatching { micRecord?.release() }
        micRecord = null
    }

    private fun softLimitToShort(sample: Float): Short {
        val maxVal = Short.MAX_VALUE.toFloat()
        val limited = when {
            sample > 28000f -> 28000f + (sample - 28000f) * 0.25f
            sample < -28000f -> -28000f + (sample + 28000f) * 0.25f
            else -> sample
        }
        return limited.coerceIn(-maxVal, maxVal).toInt().toShort()
    }
}
