package com.example.recording

import android.content.ContentValues
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.projection.MediaProjection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import com.example.data.ClipRepository
import com.example.data.RecorderSettings
import com.example.data.VideoCodec
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class CompletedCapture(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val bookmarksMs: List<Long>,
)

/**
 * Hardware-accelerated zero-copy Surface-to-MediaCodec screen capture engine tuned for
 * Realme Narzo 70 Turbo & 6GB RAM phones.
 */
class ScreenCaptureEngine(
    private val context: Context,
    private val mediaProjection: MediaProjection,
    private val settings: RecorderSettings,
    private val onProgress: (elapsedMs: Long, bytesWritten: Long, audioLevel: Float) -> Unit,
    private val onFinished: (CompletedCapture?) -> Unit,
    private val onError: (String) -> Unit,
) {
    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaMuxer: MediaMuxer? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputUri: Uri? = null
    private var outputFile: File? = null
    private var outputDisplayName: String = ""

    private var audioEngine: DualAudioCaptureEngine? = null

    private val muxerLock = Any()
    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var muxerStarted = false
    private var audioExpected = false

    @Volatile
    private var isRunning = false

    @Volatile
    private var isPaused = false

    private var captureStartNs = 0L
    private var pauseStartNs = 0L
    private var totalPausedNs = 0L
    private var lastVideoPtsUs = 0L
    private var lastAudioPtsUs = 0L
    private var bytesWritten = 0L
    private var lastProgressDispatchMs = 0L
    private var videoWidth = 1080
    private var videoHeight = 1920
    private var screenDpi = 420

    private val bookmarksMs = mutableListOf<Long>()
    private var drainThread: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            if (isRunning) {
                stopAsync()
            }
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            // Keep virtual display clean on rotation / app screen share resize
            if (isRunning && width > 0 && height > 0) {
                val (scaledW, scaledH) = computeSafeDimensions(width, height)
                runCatching {
                    virtualDisplay?.resize(scaledW, scaledH, screenDpi)
                }
            }
        }
    }

    fun start() {
        if (isRunning) return
        val started = runCatching {
            val (rawW, rawH, dpi) = currentDisplayMetrics()
            screenDpi = dpi
            val (encW, encH) = computeSafeDimensions(rawW, rawH)
            videoWidth = encW
            videoHeight = encH

            prepareOutputDestination()
            val pfd = outputPfd
            val file = outputFile
            mediaMuxer = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && pfd != null -> {
                    MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                }
                file != null -> {
                    MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                }
                else -> throw IllegalStateException("Could not create video output file.")
            }

            prepareVideoEncoder(encW, encH)

            val ae = DualAudioCaptureEngine(
                context = context,
                mediaProjection = mediaProjection,
                mode = settings.audioMode,
                internalGain = settings.internalGain,
                micGain = settings.micGain,
                lowRamMode = settings.lowRamMode,
            )
            audioExpected = ae.prepare()
            if (audioExpected) {
                audioEngine = ae
                prepareAudioEncoder()
            }

            // Mandatory Android 14+ requirement: register callback before createVirtualDisplay
            mediaProjection.registerCallback(projectionCallback, mainHandler)

            virtualDisplay = mediaProjection.createVirtualDisplay(
                "TurboRecCapture",
                encW,
                encH,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                inputSurface,
                null,
                mainHandler,
            )

            captureStartNs = System.nanoTime()
            isRunning = true
            isPaused = false
            videoEncoder?.start()
            audioEncoder?.start()

            if (audioExpected) {
                audioEngine?.start { pcmData, length ->
                    feedAudioPcm(pcmData, length)
                }
            }

            startDrainLoop()
            true
        }.getOrElse { ex ->
            cleanupOnFailure()
            onError(ex.message ?: "Unable to start hardware screen encoder.")
            false
        }
        if (!started) return
    }

    fun setPaused(paused: Boolean) {
        if (!isRunning || isPaused == paused) return
        if (paused) {
            pauseStartNs = System.nanoTime()
            isPaused = true
        } else {
            if (pauseStartNs > 0L) {
                totalPausedNs += (System.nanoTime() - pauseStartNs).coerceAtLeast(0L)
                pauseStartNs = 0L
            }
            isPaused = false
        }
        audioEngine?.setPaused(paused)
    }

    fun setMicMuted(muted: Boolean) {
        audioEngine?.micMuted = muted
    }

    fun addBookmark(): Long {
        val elapsed = currentElapsedMs()
        synchronized(bookmarksMs) {
            if (bookmarksMs.lastOrNull()?.let { elapsed - it < 1500L } != true) {
                bookmarksMs.add(elapsed)
            }
        }
        return elapsed
    }

    fun currentBookmarks(): List<Long> = synchronized(bookmarksMs) { bookmarksMs.toList() }

    fun currentElapsedMs(): Long {
        if (captureStartNs <= 0L) return 0L
        val now = if (isPaused && pauseStartNs > 0L) pauseStartNs else System.nanoTime()
        return ((now - captureStartNs - totalPausedNs).coerceAtLeast(0L)) / 1_000_000L
    }

    fun stopAsync() {
        if (!isRunning) return
        isRunning = false
        Thread({
            val finalDurationMs = currentElapsedMs()
            val savedBookmarks = currentBookmarks()
            runCatching { audioEngine?.stop() }
            runCatching { videoEncoder?.signalEndOfInputStream() }
            runCatching { drainThread?.join(2500) }
            drainThread = null

            val completed = finalizeResources(finalDurationMs, savedBookmarks)
            mainHandler.post { onFinished(completed) }
        }, "TurboRec-Stop").start()
    }

    private fun prepareOutputDestination() {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val prefix = if (settings.lowRamMode) "BGMI_Lite" else "BGMI_Turbo"
        outputDisplayName = "${prefix}_${stamp}.mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, outputDisplayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, ClipRepository.RELATIVE_VIDEO_DIR)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                values,
            ) ?: throw IllegalStateException("MediaStore failed to allocate video file.")
            outputUri = uri
            outputPfd = context.contentResolver.openFileDescriptor(uri, "rw")
                ?: throw IllegalStateException("Failed to open video file descriptor.")
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: throw IllegalStateException("External movies storage unavailable.")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, outputDisplayName)
            outputFile = file
            outputUri = Uri.fromFile(file)
        }
    }

    private fun prepareVideoEncoder(width: Int, height: Int) {
        val targetMime = settings.codec.mimeType
        val maxRefresh = currentDisplayRefreshHz()
        val targetFps = settings.fps.coerceAtMost(maxRefresh.coerceAtLeast(30)).coerceIn(24, 90)
        val bitrateBps = settings.bitrateMbps * 1_000_000

        val tryOrder = if (targetMime == VideoCodec.H265.mimeType) {
            listOf(VideoCodec.H265.mimeType, VideoCodec.H264.mimeType)
        } else {
            listOf(VideoCodec.H264.mimeType)
        }

        var lastError: Throwable? = null
        for (mime in tryOrder) {
            val ok = runCatching {
                val format = MediaFormat.createVideoFormat(mime, width, height).apply {
                    setInteger(
                        MediaFormat.KEY_COLOR_FORMAT,
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
                    )
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                    setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                    setInteger(
                        MediaFormat.KEY_BITRATE_MODE,
                        MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR,
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0) // Zero latency on gaming phones
                    }
                    if (settings.lowRamMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        setInteger(MediaFormat.KEY_OPERATING_RATE, targetFps)
                    }
                }
                val codec = MediaCodec.createEncoderByType(mime)
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = codec.createInputSurface()
                videoEncoder = codec
                true
            }.onFailure { lastError = it }.getOrDefault(false)
            if (ok) return
        }
        throw IllegalStateException("Video encoder failed: ${lastError?.message}")
    }

    private fun prepareAudioEncoder() {
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            DualAudioCaptureEngine.SAMPLE_RATE,
            DualAudioCaptureEngine.CHANNEL_COUNT,
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, if (settings.lowRamMode) 128_000 else 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, DualAudioCaptureEngine.PCM_FRAME_BYTES * 2)
        }
        audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
            configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        }
    }

    private fun feedAudioPcm(pcmData: ByteArray, length: Int) {
        val encoder = audioEncoder ?: return
        if (!isRunning || isPaused) return
        runCatching {
            val inIdx = encoder.dequeueInputBuffer(10_000L)
            if (inIdx >= 0) {
                val buffer = encoder.getInputBuffer(inIdx) ?: return@runCatching
                buffer.clear()
                val copyLen = length.coerceAtMost(buffer.remaining())
                buffer.put(pcmData, 0, copyLen)
                val nowUs = currentElapsedMs() * 1000L
                val safePts = max(nowUs, lastAudioPtsUs + 1_000L)
                lastAudioPtsUs = safePts
                encoder.queueInputBuffer(inIdx, 0, copyLen, safePts, 0)
            }
        }
    }

    private fun startDrainLoop() {
        drainThread = Thread({
            val videoInfo = MediaCodec.BufferInfo()
            val audioInfo = MediaCodec.BufferInfo()
            val startWallMs = System.currentTimeMillis()

            while (isRunning) {
                drainEncoder(videoEncoder, videoInfo, isVideo = true)
                if (audioExpected) {
                    drainEncoder(audioEncoder, audioInfo, isVideo = false)
                }

                // Fallback: start muxer with video-only if audio driver never emits format
                synchronized(muxerLock) {
                    if (!muxerStarted && videoTrackIndex >= 0 && audioExpected && audioTrackIndex < 0) {
                        if (System.currentTimeMillis() - startWallMs > 2500L) {
                            audioExpected = false
                            startMuxerIfReady()
                        }
                    }
                }

                val nowMs = System.currentTimeMillis()
                if (nowMs - lastProgressDispatchMs >= 250L) {
                    lastProgressDispatchMs = nowMs
                    val elapsed = currentElapsedMs()
                    val written = bytesWritten
                    val level = audioEngine?.currentPeakLevel ?: 0f
                    mainHandler.post { onProgress(elapsed, written, level) }
                }
            }

            // Final flush after stop signal
            repeat(8) {
                drainEncoder(videoEncoder, videoInfo, isVideo = true)
                if (audioExpected) drainEncoder(audioEncoder, audioInfo, isVideo = false)
            }
        }, "TurboRec-MuxDrain").apply { start() }
    }

    private fun drainEncoder(
        encoder: MediaCodec?,
        info: MediaCodec.BufferInfo,
        isVideo: Boolean,
    ) {
        encoder ?: return
        while (true) {
            val outIdx = runCatching { encoder.dequeueOutputBuffer(info, 8_000L) }.getOrDefault(MediaCodec.INFO_TRY_AGAIN_LATER)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (!muxerStarted) {
                            val track = mediaMuxer?.addTrack(encoder.outputFormat) ?: -1
                            if (isVideo) videoTrackIndex = track else audioTrackIndex = track
                            startMuxerIfReady()
                        }
                    }
                }
                outIdx >= 0 -> {
                    val outBuf = encoder.getOutputBuffer(outIdx)
                    if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                        val shouldWrite = !isPaused && muxerStarted
                        if (shouldWrite) {
                            val trackIdx = if (isVideo) videoTrackIndex else audioTrackIndex
                            if (trackIdx >= 0) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                // Rewrite monotonic PTS so pause/resume stays perfectly seamless
                                val ptsUs = if (isVideo) {
                                    val candidate = currentElapsedMs() * 1000L
                                    val monotonic = max(candidate, lastVideoPtsUs + 1_000L)
                                    lastVideoPtsUs = monotonic
                                    monotonic
                                } else {
                                    info.presentationTimeUs.coerceAtLeast(0L)
                                }
                                info.presentationTimeUs = ptsUs
                                synchronized(muxerLock) {
                                    if (muxerStarted) {
                                        runCatching {
                                            mediaMuxer?.writeSampleData(trackIdx, outBuf, info)
                                            bytesWritten += info.size.toLong()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    runCatching { encoder.releaseOutputBuffer(outIdx, false) }
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                }
                else -> return
            }
        }
    }

    private fun startMuxerIfReady() {
        val readyVideo = videoTrackIndex >= 0
        val readyAudio = !audioExpected || audioTrackIndex >= 0
        if (readyVideo && readyAudio && !muxerStarted) {
            runCatching {
                mediaMuxer?.start()
                muxerStarted = true
            }
        }
    }

    private fun finalizeResources(durationMs: Long, savedBookmarks: List<Long>): CompletedCapture? {
        runCatching { mediaProjection.unregisterCallback(projectionCallback) }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { videoEncoder?.stop() }
        runCatching { videoEncoder?.release() }
        videoEncoder = null
        runCatching { inputSurface?.release() }
        inputSurface = null
        runCatching { audioEncoder?.stop() }
        runCatching { audioEncoder?.release() }
        audioEncoder = null

        var muxerOk = false
        synchronized(muxerLock) {
            if (muxerStarted) {
                muxerOk = runCatching { mediaMuxer?.stop() }.isSuccess
            }
            runCatching { mediaMuxer?.release() }
            mediaMuxer = null
            muxerStarted = false
        }

        runCatching { outputPfd?.close() }
        outputPfd = null
        runCatching { mediaProjection.stop() }

        val uri = outputUri
        if (uri == null || !muxerOk || bytesWritten < 1024L) {
            cleanupInvalidOutput(uri)
            return null
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                    put(MediaStore.Video.Media.DURATION, durationMs)
                }
                context.contentResolver.update(uri, values, null, null)
            }
        }

        return CompletedCapture(
            uri = uri,
            displayName = outputDisplayName,
            durationMs = durationMs,
            sizeBytes = bytesWritten,
            bookmarksMs = savedBookmarks,
        )
    }

    private fun cleanupOnFailure() {
        isRunning = false
        runCatching { audioEngine?.stop() }
        audioEngine = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { videoEncoder?.release() }
        videoEncoder = null
        runCatching { inputSurface?.release() }
        inputSurface = null
        runCatching { audioEncoder?.release() }
        audioEncoder = null
        runCatching { mediaMuxer?.release() }
        mediaMuxer = null
        runCatching { outputPfd?.close() }
        outputPfd = null
        cleanupInvalidOutput(outputUri)
    }

    private fun cleanupInvalidOutput(uri: Uri?) {
        if (uri != null && uri.scheme == "content") {
            runCatching { context.contentResolver.delete(uri, null, null) }
        }
        outputFile?.let { runCatching { if (it.exists()) it.delete() } }
    }

    private fun currentDisplayMetrics(): Triple<Int, Int, Int> {
        val wm = context.getSystemService(WindowManager::class.java)
        val dpi = context.resources.displayMetrics.densityDpi
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.maximumWindowMetrics.bounds
            Triple(bounds.width().coerceAtLeast(480), bounds.height().coerceAtLeast(480), dpi)
        } else {
            val dm = context.resources.displayMetrics
            Triple(dm.widthPixels.coerceAtLeast(480), dm.heightPixels.coerceAtLeast(480), dpi)
        }
    }

    private fun currentDisplayRefreshHz(): Int {
        return runCatching {
            val dm = context.getSystemService(DisplayManager::class.java)
            dm?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate?.toInt() ?: 60
        }.getOrDefault(60)
    }

    private fun computeSafeDimensions(displayW: Int, displayH: Int): Pair<Int, Int> {
        val isLandscape = displayW > displayH
        val targetShort = settings.resolution.shortSide
        val rawShort = min(displayW, displayH).toFloat()
        val rawLong = max(displayW, displayH).toFloat()
        val scale = (targetShort / rawShort).coerceAtMost(1f)
        val scaledShort = roundDown16((rawShort * scale).toInt())
        val scaledLong = roundDown16((rawLong * scale).toInt())
        return if (isLandscape) scaledLong to scaledShort else scaledShort to scaledLong
    }

    private fun roundDown16(value: Int): Int = ((value / 16) * 16).coerceAtLeast(256)
}
