package com.example.editor

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import com.example.data.ClipRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TrimResult(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
)

/**
 * Lossless zero-reencode MP4 video trimmer powered by MediaExtractor + MediaMuxer.
 * Uses a single reusable 1MB direct ByteBuffer so trimming 1080p60 BGMI clips takes < 1s
 * with virtually zero RAM overhead on 6GB RAM phones.
 */
object LosslessVideoTrimmer {

    private const val COPY_BUFFER_BYTES = 1 * 1024 * 1024

    suspend fun trim(
        context: Context,
        sourceUri: Uri,
        sourceDisplayName: String,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit,
    ): Result<TrimResult> = withContext(Dispatchers.IO) {
        var extractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var outPfd: ParcelFileDescriptor? = null
        var outUri: Uri? = null
        var outFile: File? = null
        var muxerStarted = false

        try {
            val safeStartMs = startMs.coerceAtLeast(0L)
            val safeEndMs = endMs.coerceAtLeast(safeStartMs + 300L)
            val startUs = safeStartMs * 1000L
            val endUs = safeEndMs * 1000L
            val rangeUs = (endUs - startUs).coerceAtLeast(1L)

            val ext = MediaExtractor()
            extractor = ext
            ext.setDataSource(context, sourceUri, null)

            val baseName = sourceDisplayName
                .substringBeforeLast(".")
                .replace(Regex("[^A-Za-z0-9_\\-]"), "_")
                .take(28)
            val stamp = SimpleDateFormat("HHmmss", Locale.US).format(Date())
            val outName = "${baseName}_trim_${stamp}.mp4"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, outName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, ClipRepository.RELATIVE_VIDEO_DIR)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    values,
                ) ?: return@withContext Result.failure(IllegalStateException("Unable to create trimmed video entry."))
                outUri = uri
                outPfd = context.contentResolver.openFileDescriptor(uri, "rw")
                    ?: return@withContext Result.failure(IllegalStateException("Failed to open output descriptor."))
                muxer = MediaMuxer(outPfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                    ?: return@withContext Result.failure(IllegalStateException("Movies storage unavailable."))
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, outName)
                outFile = file
                outUri = Uri.fromFile(file)
                muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            }

            // Preserve source orientation metadata if present
            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(context, sourceUri)
                val rotation = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
                if (rotation != 0) muxer.setOrientationHint(rotation)
            }
            runCatching { retriever.release() }

            val trackMap = mutableMapOf<Int, Int>()
            for (i in 0 until ext.trackCount) {
                val format = ext.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    ext.selectTrack(i)
                    trackMap[i] = muxer.addTrack(format)
                }
            }
            if (trackMap.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("No playable audio or video tracks found."))
            }

            muxer.start()
            muxerStarted = true

            // Single reusable 1 MB direct buffer — minimal GC & RAM draw
            val buffer = ByteBuffer.allocateDirect(COPY_BUFFER_BYTES)
            val bufferInfo = MediaCodec.BufferInfo()
            ext.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            var firstSampleUs = -1L
            var totalBytes = 0L

            while (true) {
                val trackIndex = ext.sampleTrackIndex
                if (trackIndex < 0) break
                val outTrack = trackMap[trackIndex]
                val sampleTimeUs = ext.sampleTime
                if (sampleTimeUs > endUs) break

                if (outTrack != null) {
                    buffer.clear()
                    val sampleSize = ext.readSampleData(buffer, 0)
                    if (sampleSize < 0) break

                    if (firstSampleUs < 0L) {
                        firstSampleUs = sampleTimeUs
                    }
                    val adjustedPts = (sampleTimeUs - firstSampleUs).coerceAtLeast(0L)
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = adjustedPts
                    bufferInfo.flags = ext.sampleFlags
                    muxer.writeSampleData(outTrack, buffer, bufferInfo)
                    totalBytes += sampleSize.toLong()

                    val progress = ((sampleTimeUs - startUs).toFloat() / rangeUs.toFloat()).coerceIn(0f, 0.99f)
                    onProgress(progress)
                }
                ext.advance()
            }

            muxer.stop()
            muxerStarted = false
            muxer.release()
            muxer = null
            ext.release()
            extractor = null
            outPfd?.close()
            outPfd = null

            val finalDurationMs = (safeEndMs - safeStartMs).coerceAtLeast(0L)
            val finalUri = outUri ?: return@withContext Result.failure(IllegalStateException("Output URI missing."))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                    put(MediaStore.Video.Media.DURATION, finalDurationMs)
                }
                context.contentResolver.update(finalUri, values, null, null)
            }

            onProgress(1f)
            Result.success(
                TrimResult(
                    uri = finalUri,
                    displayName = outName,
                    durationMs = finalDurationMs,
                    sizeBytes = totalBytes,
                )
            )
        } catch (ex: Exception) {
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor?.release() }
            runCatching { outPfd?.close() }
            outUri?.let { uri ->
                if (uri.scheme == "content") runCatching { context.contentResolver.delete(uri, null, null) }
            }
            outFile?.let { runCatching { if (it.exists()) it.delete() } }
            Result.failure(ex)
        }
    }
}
