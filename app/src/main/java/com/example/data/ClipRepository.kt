package com.example.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ClipRepository(private val context: Context) {

    companion object {
        const val RELATIVE_VIDEO_DIR = "Movies/TurboRec"
        private const val MAX_THUMB_CACHE_KB = 12 * 1024 // 12 MB strict cap for 6GB RAM phones
    }

    private val thumbCache = object : LruCache<String, Bitmap>(MAX_THUMB_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    fun clearThumbnailCache() {
        thumbCache.evictAll()
    }

    suspend fun loadClips(bookmarksMap: Map<String, List<Long>>): List<RecordedClip> =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                queryMediaStoreClips(bookmarksMap)
            } else {
                queryLegacyAppFiles(bookmarksMap)
            }
        }

    private fun queryMediaStoreClips(bookmarksMap: Map<String, List<Long>>): List<RecordedClip> {
        val clips = mutableListOf<RecordedClip>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.RELATIVE_PATH,
        )
        val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%TurboRec%")
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "TurboRec_$id.mp4"
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id,
                    )
                    val sizeBytes = cursor.getLong(sizeCol)
                    if (sizeBytes <= 0L) continue
                    clips.add(
                        RecordedClip(
                            id = id,
                            uri = uri,
                            displayName = name,
                            durationMs = cursor.getLong(durCol),
                            sizeBytes = sizeBytes,
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            dateAddedSec = cursor.getLong(dateCol),
                            mimeType = cursor.getString(mimeCol) ?: "video/mp4",
                            bookmarksMs = bookmarksMap[name] ?: emptyList(),
                        )
                    )
                }
            }
        }
        return clips
    }

    private fun queryLegacyAppFiles(bookmarksMap: Map<String, List<Long>>): List<RecordedClip> {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: return emptyList()
        val files = dir.listFiles { file ->
            file.isFile && file.extension.equals("mp4", ignoreCase = true) && file.length() > 0L
        }?.sortedByDescending { it.lastModified() } ?: return emptyList()

        return files.mapIndexed { idx, file ->
            var duration = 0L
            var width = 0
            var height = 0
            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(file.absolutePath)
                duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            }
            runCatching { retriever.release() }
            RecordedClip(
                id = idx.toLong() + file.lastModified(),
                uri = Uri.fromFile(file),
                displayName = file.name,
                durationMs = duration,
                sizeBytes = file.length(),
                width = width,
                height = height,
                dateAddedSec = file.lastModified() / 1000L,
                mimeType = "video/mp4",
                bookmarksMs = bookmarksMap[file.name] ?: emptyList(),
            )
        }
    }

    /** Builds a clip descriptor for a video chosen via the zero-permission Android Photo Picker. */
    suspend fun inspectPickedVideo(uri: Uri): RecordedClip? = withContext(Dispatchers.IO) {
        var displayName = "Imported_Video.mp4"
        var sizeBytes = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = c.getLong(sizeIdx)
                }
            }
        }
        val retriever = MediaMetadataRetriever()
        var duration = 0L
        var width = 0
        var height = 0
        val ok = runCatching {
            retriever.setDataSource(context, uri)
            duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            true
        }.getOrDefault(false)
        runCatching { retriever.release() }
        if (!ok || duration <= 0L) return@withContext null

        RecordedClip(
            id = uri.hashCode().toLong(),
            uri = uri,
            displayName = displayName,
            durationMs = duration,
            sizeBytes = sizeBytes,
            width = width,
            height = height,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            mimeType = context.contentResolver.getType(uri) ?: "video/mp4",
            isExternalImport = true,
        )
    }

    suspend fun loadCardThumbnail(uri: Uri, maxDimPx: Int = 320): Bitmap? =
        withContext(Dispatchers.IO) {
            val cacheKey = "${uri}_$maxDimPx"
            thumbCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }
            val retriever = MediaMetadataRetriever()
            val bmp = runCatching {
                retriever.setDataSource(context, uri)
                val raw = retriever.getFrameAtTime(
                    500_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                ) ?: return@runCatching null
                scaleDown(raw, maxDimPx)
            }.getOrNull()
            runCatching { retriever.release() }
            if (bmp != null) {
                thumbCache.put(cacheKey, bmp)
            }
            bmp
        }

    /** Extracts lightweight filmstrip thumbnails strictly capped for 6GB RAM phones. */
    suspend fun loadFilmstripFrames(
        uri: Uri,
        durationMs: Long,
        count: Int = 10,
        targetHeightPx: Int = 108,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (durationMs <= 0L || count <= 0) return@withContext emptyList()
        val frames = mutableListOf<Bitmap>()
        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(context, uri)
            val stepUs = (durationMs * 1000L) / count.coerceAtLeast(1)
            for (i in 0 until count) {
                val timeUs = (i * stepUs + stepUs / 2).coerceAtLeast(0L)
                val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        targetHeightPx * 2,
                        targetHeightPx,
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?.let { scaleDown(it, targetHeightPx * 2) }
                }
                if (raw != null) {
                    frames.add(raw)
                }
            }
        }
        runCatching { retriever.release() }
        frames
    }

    suspend fun renameClip(clip: RecordedClip, newBaseName: String): Boolean =
        withContext(Dispatchers.IO) {
            val sanitized = newBaseName.trim()
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .removeSuffix(".mp4")
                .ifBlank { return@withContext false }
            val finalName = "$sanitized.mp4"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && clip.uri.scheme == "content") {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, finalName)
                }
                runCatching {
                    context.contentResolver.update(clip.uri, values, null, null) > 0
                }.getOrDefault(false)
            } else if (clip.uri.scheme == "file" && clip.uri.path != null) {
                val oldFile = File(clip.uri.path!!)
                val newFile = File(oldFile.parentFile, finalName)
                runCatching { oldFile.renameTo(newFile) }.getOrDefault(false)
            } else {
                false
            }
        }

    suspend fun deleteClip(clip: RecordedClip): Boolean = withContext(Dispatchers.IO) {
        if (clip.isExternalImport) return@withContext false
        if (clip.uri.scheme == "content") {
            runCatching {
                context.contentResolver.delete(clip.uri, null, null) > 0
            }.getOrDefault(false)
        } else if (clip.uri.scheme == "file" && clip.uri.path != null) {
            runCatching { File(clip.uri.path!!).delete() }.getOrDefault(false)
        } else {
            false
        }
    }

    fun buildShareIntent(clip: RecordedClip): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = clip.mimeType.ifBlank { "video/mp4" }
            putExtra(Intent.EXTRA_STREAM, clip.uri)
            putExtra(Intent.EXTRA_TITLE, clip.displayName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun scaleDown(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= maxDim || maxSide <= 0) return src
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, w, h, true)
        if (scaled !== src) src.recycle()
        return scaled
    }
}
